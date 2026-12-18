package main

import (
	"context"
	"fmt"
	"log"
	"net"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/config"
	"github.com/Alisher077s/dariq-android/backend/internal/health"
	"github.com/Alisher077s/dariq-android/backend/internal/profile"
)

func main() {
	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	db, err := config.Database(ctx)
	cancel()
	if err != nil {
		log.Fatal("database unavailable: ", err)
	}
	defer db.Close()
	vault, err := config.Vault()
	if err != nil {
		log.Fatal(err)
	}
	api, err := profile.NewServer(&profile.Postgres{DB: db}, vault)
	if err != nil {
		log.Fatal(err)
	}
	addr := os.Getenv("DARIQ_LISTEN")
	if addr == "" {
		addr = "127.0.0.1:8080"
	}
	cert, key := os.Getenv("DARIQ_TLS_CERT"), os.Getenv("DARIQ_TLS_KEY")
	if (cert == "") != (key == "") {
		log.Fatal("both TLS certificate and key are required")
	}
	host, _, err := net.SplitHostPort(addr)
	if err != nil {
		log.Fatal("invalid listen address")
	}
	ip := net.ParseIP(host)
	loopback := host == "localhost" || (ip != nil && ip.IsLoopback())
	if cert == "" && !loopback && os.Getenv("DARIQ_BEHIND_TLS_PROXY") != "1" {
		log.Fatal("non-loopback HTTP requires a TLS reverse proxy")
	}
	mux := http.NewServeMux()
	mux.HandleFunc("GET /readyz", health.Ready(func(ctx context.Context) error {
		var ready bool
		if err := db.QueryRow(ctx, "SELECT EXISTS(SELECT 1 FROM schema_migrations WHERE version=1)").Scan(&ready); err != nil {
			return err
		}
		if !ready {
			return fmt.Errorf("schema not ready")
		}
		return nil
	}))
	mux.Handle("/", api.Handler())
	srv := &http.Server{Addr: addr, Handler: mux, ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout: 15 * time.Second, WriteTimeout: 30 * time.Second, IdleTimeout: 60 * time.Second, MaxHeaderBytes: 16 << 10}
	stopCtx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	store := &profile.Postgres{DB: db}
	cleanupDone := make(chan struct{})
	go func() {
		defer close(cleanupDone)
		ticker := time.NewTicker(time.Hour)
		defer ticker.Stop()
		for {
			ctx, cancel := context.WithTimeout(stopCtx, 5*time.Second)
			err := store.PurgeExpiredSessions(ctx)
			cancel()
			if err != nil && stopCtx.Err() == nil {
				log.Print("Expired session cleanup failed")
			}
			select {
			case <-stopCtx.Done():
				return
			case <-ticker.C:
			}
		}
	}()
	log.Print("DariQ API listening on ", addr)
	serveErr := make(chan error, 1)
	go func() {
		if cert != "" {
			serveErr <- srv.ListenAndServeTLS(cert, key)
		} else {
			serveErr <- srv.ListenAndServe()
		}
	}()
	select {
	case err = <-serveErr:
		stop()
	case <-stopCtx.Done():
		shutdown, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		err = srv.Shutdown(shutdown)
		cancel()
		if err != nil {
			log.Print("Graceful shutdown timed out")
			_ = srv.Close()
		}
	}
	<-cleanupDone
	if err != nil && err != http.ErrServerClosed {
		log.Fatal("API stopped: ", err)
	}
}
