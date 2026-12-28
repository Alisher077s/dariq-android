// Package catalog provides a narrow public proxy to Kazakhstan's open medicine register.
package catalog

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
	"unicode"

	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
)

const (
	DatasetIndex = "gosudarstvenniy_reestr_lekarst"
	OfficialURL  = "https://register.ndda.kz/register.php/"
	DataURL      = "https://data.egov.kz/datasets/view?index=" + DatasetIndex
	maxResults   = 20
)

var ErrNotConfigured = errors.New("Kazakhstan catalog is not configured")

// Entry is a register record. Missing source fields remain empty.
type Entry struct {
	RegistrationNumber string `json:"registrationNumber"`
	TradeName          string `json:"tradeName"`
	INN                string `json:"inn,omitempty"`
	Form               string `json:"form,omitempty"`
	Manufacturer       string `json:"manufacturer,omitempty"`
	Country            string `json:"country,omitempty"`
	RegistrationDate   string `json:"registrationDate,omitempty"`
	ExpiryDate         string `json:"expiryDate,omitempty"`
	Status             string `json:"status,omitempty"`
}

type Searcher interface {
	Search(context.Context, string) ([]Entry, error)
}

type EgovClient struct {
	apiKey string
	base   string
	http   *http.Client

	mu           sync.Mutex
	version      string
	versionUntil time.Time
}

func NewEgovClient(apiKey string) *EgovClient {
	return newEgovClient(apiKey, "https://data.egov.kz", &http.Client{Timeout: 12 * time.Second})
}

func newEgovClient(apiKey, base string, client *http.Client) *EgovClient {
	if client == nil {
		client = &http.Client{Timeout: 12 * time.Second}
	}
	return &EgovClient{apiKey: strings.TrimSpace(apiKey), base: strings.TrimRight(base, "/"), http: client}
}

func (c *EgovClient) Search(ctx context.Context, query string) ([]Entry, error) {
	if c == nil || c.apiKey == "" {
		return nil, ErrNotConfigured
	}
	version, err := c.currentVersion(ctx)
	if err != nil {
		return nil, err
	}
	source, _ := json.Marshal(map[string]any{
		"size": maxResults,
		"query": map[string]any{"fuzzy_like_this": map[string]any{
			"fields": []string{"_all"}, "like_text": query, "fuzziness": "2",
		}},
	})
	u, err := url.Parse(c.base + "/api/v4/" + DatasetIndex + "/" + url.PathEscape(version))
	if err != nil {
		return nil, err
	}
	q := u.Query()
	q.Set("apiKey", c.apiKey)
	q.Set("source", string(source))
	u.RawQuery = q.Encode()

	var rows []map[string]json.RawMessage
	if err := c.getJSON(ctx, u.String(), &rows); err != nil {
		return nil, err
	}
	entries := make([]Entry, 0, len(rows))
	seen := make(map[string]struct{}, len(rows))
	for _, row := range rows {
		entry := parseEntry(row)
		if entry.TradeName == "" {
			continue
		}
		if entry.RegistrationNumber == "" {
			entry.RegistrationNumber = fallbackID(entry)
		}
		if _, ok := seen[entry.RegistrationNumber]; ok {
			continue
		}
		seen[entry.RegistrationNumber] = struct{}{}
		entries = append(entries, entry)
	}
	return entries, nil
}

func (c *EgovClient) currentVersion(ctx context.Context) (string, error) {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.version != "" && time.Now().Before(c.versionUntil) {
		return c.version, nil
	}
	u := c.base + "/api/v4/mapping/" + DatasetIndex
	parsed, err := url.Parse(u)
	if err != nil {
		return "", err
	}
	q := parsed.Query()
	q.Set("apiKey", c.apiKey)
	parsed.RawQuery = q.Encode()
	var response map[string]struct {
		Mappings map[string]json.RawMessage `json:"mappings"`
	}
	if err := c.getJSON(ctx, parsed.String(), &response); err != nil {
		return "", err
	}
	versions := make([]int, 0)
	for key := range response[DatasetIndex].Mappings {
		if !strings.HasPrefix(key, "v") {
			continue
		}
		n, err := strconv.Atoi(strings.TrimPrefix(key, "v"))
		if err == nil && n > 0 {
			versions = append(versions, n)
		}
	}
	if len(versions) == 0 {
		return "", errors.New("register version unavailable")
	}
	sort.Ints(versions)
	c.version = "v" + strconv.Itoa(versions[len(versions)-1])
	c.versionUntil = time.Now().Add(6 * time.Hour)
	return c.version, nil
}

func (c *EgovClient) getJSON(ctx context.Context, rawURL string, dst any) error {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, rawURL, nil)
	if err != nil {
		return err
	}
	req.Header.Set("Accept", "application/json")
	resp, err := c.http.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return fmt.Errorf("data.egov.kz returned status %d", resp.StatusCode)
	}
	body, err := io.ReadAll(io.LimitReader(resp.Body, (2<<20)+1))
	if err != nil {
		return err
	}
	if len(body) > 2<<20 {
		return errors.New("data.egov.kz response too large")
	}
	if err := json.Unmarshal(body, dst); err != nil {
		return err
	}
	return nil
}

func parseEntry(row map[string]json.RawMessage) Entry {
	get := func(aliases ...string) string {
		keys := make(map[string]string, len(row))
		for k := range row {
			keys[normalizeKey(k)] = k
		}
		for _, alias := range aliases {
			if raw, ok := row[keys[normalizeKey(alias)]]; ok {
				var s string
				if json.Unmarshal(raw, &s) == nil {
					return strings.TrimSpace(s)
				}
				var n json.Number
				if json.Unmarshal(raw, &n) == nil {
					return n.String()
				}
			}
		}
		return ""
	}
	return Entry{
		RegistrationNumber: get("registrationNumber", "registrationNo", "regNumber", "regNo", "number", "№", "регистрационный номер", "рег. номер"),
		TradeName:          get("tradeName", "tradename", "trade_name", "brandName", "name", "торговое название", "торговое наименование"),
		INN:                get("inn", "genericName", "internationalNonproprietaryName", "мнн", "мнг"),
		Form:               get("form", "dosageForm", "pharmaceuticalForm", "лекарственная форма", "лек. форма"),
		Manufacturer:       get("manufacturer", "manufacturerName", "производитель"),
		Country:            get("country", "countryName", "страна"),
		RegistrationDate:   get("registrationDate", "registrationdate", "regDate", "дата регистрации"),
		ExpiryDate:         get("expiryDate", "expirydate", "validUntil", "срок действия до", "дата истечения", "дата истечение"),
		Status:             get("status", "registrationStatus", "статус", "статус регистрации"),
	}
}

func normalizeKey(s string) string {
	var b strings.Builder
	for _, r := range strings.ToLower(s) {
		if unicode.IsLetter(r) || unicode.IsNumber(r) {
			b.WriteRune(r)
		}
	}
	return b.String()
}

func fallbackID(e Entry) string {
	return strings.Join([]string{e.TradeName, e.Manufacturer, e.RegistrationDate}, "|")
}

type Handler struct {
	Searcher Searcher
	Limiter  *httputil.Limiter
}

func (h *Handler) Search(w http.ResponseWriter, r *http.Request) {
	if h.Limiter != nil && !h.Limiter.RequireRateLimit(w, r, "kz-catalog", 30) {
		return
	}
	query := strings.TrimSpace(r.URL.Query().Get("q"))
	if len([]rune(query)) < 2 || len([]rune(query)) > 100 {
		httputil.Fail(w, http.StatusBadRequest, "query must contain 2 to 100 characters", "INVALID_QUERY")
		return
	}
	if h.Searcher == nil {
		httputil.Fail(w, http.StatusServiceUnavailable, "Kazakhstan catalog is not configured", "CATALOG_NOT_CONFIGURED")
		return
	}
	entries, err := h.Searcher.Search(r.Context(), query)
	if errors.Is(err, ErrNotConfigured) {
		httputil.Fail(w, http.StatusServiceUnavailable, "Kazakhstan catalog is not configured", "CATALOG_NOT_CONFIGURED")
		return
	}
	if err != nil {
		httputil.Fail(w, http.StatusBadGateway, "official register is temporarily unavailable", "CATALOG_UNAVAILABLE")
		return
	}
	if entries == nil {
		entries = []Entry{}
	}
	if len(entries) > maxResults {
		entries = entries[:maxResults]
	}
	httputil.Reply(w, http.StatusOK, map[string]any{"entries": entries, "source": DataURL, "officialRegister": OfficialURL})
}
