package catalog

import (
	"context"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestEgovSearchUsesLatestVersionAndMapsRecord(t *testing.T) {
	var requestedVersion string
	transport := roundTripFunc(func(r *http.Request) (*http.Response, error) {
		if r.URL.Query().Get("apiKey") != "test-key" {
			t.Fatalf("API key was not sent to upstream")
		}
		var body string
		switch r.URL.Path {
		case "/api/v4/mapping/" + DatasetIndex:
			body = `{"gosudarstvenniy_reestr_lekarst":{"mappings":{"v4":{},"v12":{}}}}`
		case "/api/v4/" + DatasetIndex + "/v12":
			requestedVersion = "v12"
			var source map[string]any
			if err := json.Unmarshal([]byte(r.URL.Query().Get("source")), &source); err != nil {
				t.Fatalf("invalid source query: %v", err)
			}
			if source["size"] != float64(maxResults) {
				t.Fatalf("expected bounded result size, got %#v", source["size"])
			}
			body = `[{"Рег. номер":"KZ-123","Торговое название":"Example","МНН":"Example INN","Лек. форма":"tablets","Производитель":"Local Pharma","Страна":"KAZAKHSTAN","Дата регистрации":"01.02.2025","Дата истечение":"01.02.2030"}]`
		default:
			t.Fatalf("unexpected request path %s", r.URL.Path)
		}
		return &http.Response{StatusCode: http.StatusOK, Header: make(http.Header), Body: io.NopCloser(strings.NewReader(body))}, nil
	})

	c := newEgovClient("test-key", "https://data.egov.kz", &http.Client{Transport: transport})
	entries, err := c.Search(context.Background(), "example")
	if err != nil {
		t.Fatalf("Search() error: %v", err)
	}
	if requestedVersion != "v12" {
		t.Fatalf("expected latest mapped version v12, got %q", requestedVersion)
	}
	if len(entries) != 1 {
		t.Fatalf("expected 1 entry, got %d", len(entries))
	}
	want := Entry{RegistrationNumber: "KZ-123", TradeName: "Example", INN: "Example INN", Form: "tablets",
		Manufacturer: "Local Pharma", Country: "KAZAKHSTAN", RegistrationDate: "01.02.2025", ExpiryDate: "01.02.2030"}
	if entries[0] != want {
		t.Fatalf("entry mismatch:\n got %#v\nwant %#v", entries[0], want)
	}
}

type roundTripFunc func(*http.Request) (*http.Response, error)

func (f roundTripFunc) RoundTrip(r *http.Request) (*http.Response, error) { return f(r) }

func TestSearchWithoutApiKeyIsNotConfigured(t *testing.T) {
	c := newEgovClient("", "https://data.egov.kz", nil)
	if _, err := c.Search(context.Background(), "medicine"); err != ErrNotConfigured {
		t.Fatalf("expected ErrNotConfigured, got %v", err)
	}
}

func TestHandlerValidatesQueryAndReturnsNotConfigured(t *testing.T) {
	h := &Handler{Searcher: newEgovClient("", "https://data.egov.kz", nil)}
	for _, tc := range []struct {
		query string
		want  int
	}{{"a", http.StatusBadRequest}, {"paracetamol", http.StatusServiceUnavailable}} {
		req := httptest.NewRequest(http.MethodGet, "/api/v1/catalog/kz?q="+tc.query, nil)
		res := httptest.NewRecorder()
		h.Search(res, req)
		if res.Code != tc.want {
			t.Fatalf("query %q: status = %d, want %d", tc.query, res.Code, tc.want)
		}
	}
}
