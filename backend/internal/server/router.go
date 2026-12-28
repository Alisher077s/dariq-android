package server

import (
	"context"
	"net/http"

	"github.com/Alisher077s/dariq-android/backend/internal/catalog"
	"github.com/Alisher077s/dariq-android/backend/internal/doselog"
	"github.com/Alisher077s/dariq-android/backend/internal/favorite"
	"github.com/Alisher077s/dariq-android/backend/internal/health"
	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
	"github.com/Alisher077s/dariq-android/backend/internal/medicine"
	"github.com/Alisher077s/dariq-android/backend/internal/metrics"
	"github.com/Alisher077s/dariq-android/backend/internal/profile"
	"github.com/Alisher077s/dariq-android/backend/internal/schedule"
	syncapi "github.com/Alisher077s/dariq-android/backend/internal/sync"
)

// Dependencies bundles every handler dependency needed to construct the HTTP router.
type Dependencies struct {
	Profile   *profile.Server
	Sync      *syncapi.Postgres
	ReadyPing func(context.Context) error
	Metrics   *metrics.Counters
	Limiter   *httputil.Limiter
	Catalog   *catalog.Handler
}

// NewRouter builds the complete DariQ HTTP handler with all /api/v1 routes and probes.
func NewRouter(d Dependencies) http.Handler {
	mux := http.NewServeMux()
	if d.Catalog != nil {
		mux.HandleFunc("GET /api/v1/catalog/kz", d.Catalog.Search)
	}
	if d.ReadyPing != nil {
		mux.HandleFunc("GET /readyz", health.Ready(d.ReadyPing))
	}
	if d.Metrics != nil {
		// Only authenticated admins can inspect aggregate operational counters.
		mux.HandleFunc("GET /api/v1/admin/metrics", d.Profile.AuthHandler(func(w http.ResponseWriter, r *http.Request, rec profile.Record) {
			if rec.Role != "admin" {
				httputil.Fail(w, http.StatusForbidden, "access denied", "FORBIDDEN")
				return
			}
			httputil.Reply(w, http.StatusOK, d.Metrics.Snapshot())
		}))
	}

	if d.Sync != nil {
		medH := &medicine.Handler{Service: d.Sync}
		favH := &favorite.Handler{Service: d.Sync}
		schedH := &schedule.Handler{Service: d.Sync}
		logH := &doselog.Handler{Service: d.Sync}
		syncH := &syncapi.Handler{Store: d.Sync, Limiter: d.Limiter, Metrics: d.Metrics}

		authed := func(fn func(http.ResponseWriter, *http.Request, string)) http.HandlerFunc {
			return d.Profile.AuthHandler(func(w http.ResponseWriter, r *http.Request, rec profile.Record) {
				fn(w, r, rec.ID)
			})
		}

		mux.HandleFunc("GET /api/v1/medicines", authed(medH.List))
		mux.HandleFunc("GET /api/v1/medicines/{id}", authed(medH.Get))
		mux.HandleFunc("POST /api/v1/medicines", authed(medH.Create))
		mux.HandleFunc("DELETE /api/v1/medicines/{id}", authed(medH.Delete))

		mux.HandleFunc("GET /api/v1/favorites", authed(favH.List))
		mux.HandleFunc("POST /api/v1/favorites", authed(favH.Create))
		mux.HandleFunc("DELETE /api/v1/favorites/{id}", authed(favH.Delete))

		mux.HandleFunc("GET /api/v1/schedules", authed(schedH.List))
		mux.HandleFunc("POST /api/v1/schedules", authed(schedH.Create))
		mux.HandleFunc("PATCH /api/v1/schedules/{id}", authed(schedH.Patch))
		mux.HandleFunc("DELETE /api/v1/schedules/{id}", authed(schedH.Delete))

		mux.HandleFunc("GET /api/v1/dose-logs", authed(logH.List))
		mux.HandleFunc("POST /api/v1/dose-logs", authed(logH.Create))

		mux.HandleFunc("GET /api/v1/sync/consent", authed(syncH.GetConsent))
		mux.HandleFunc("PUT /api/v1/sync/consent", authed(syncH.PutConsent))
		mux.HandleFunc("DELETE /api/v1/sync/data", authed(syncH.DeleteData))
		mux.HandleFunc("POST /api/v1/sync", authed(syncH.PostSync))
		mux.HandleFunc("GET /api/v1/sync/changes", authed(syncH.GetChanges))
	}

	mux.Handle("/", d.Profile.Handler())
	return d.Metrics.Wrap(mux)
}
