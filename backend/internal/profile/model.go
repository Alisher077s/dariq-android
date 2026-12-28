package profile

import (
	"errors"
	"net/mail"
	"strings"
	"time"
	"unicode/utf8"
)

var (
	ErrNotFound     = errors.New("not found")
	ErrConflict     = errors.New("conflict")
	ErrInvalid      = errors.New("invalid input")
	ErrUnauthorized = errors.New("unauthorized")
	ErrForbidden    = errors.New("forbidden")
	ErrBlocked      = errors.New("account blocked")
)

// Health fields are entered by the user. DariQ does not infer diagnoses.
type Profile struct {
	FirstName   string   `json:"firstName"`
	LastName    string   `json:"lastName"`
	IIN         string   `json:"iin"`
	Medicines   []string `json:"medicines"`
	Conditions  []string `json:"conditions"`
	ShareHealth bool     `json:"shareHealth"`
}

type User struct {
	ID      string  `json:"id"`
	Email   string  `json:"email"`
	Role    string  `json:"role"`
	Profile Profile `json:"profile"`
	Version int64   `json:"version"`
}

type Record struct {
	ID, Email, Role          string
	PasswordHash, Ciphertext []byte
	Version                  int64
	Blocked                  bool
}

// AuditEntry is one administrative or account action. It names who acted on whom and when;
// it never carries profile values, old or new.
type AuditEntry struct {
	ID           int64     `json:"id"`
	Action       string    `json:"action"`
	ActorID      string    `json:"actorId"`
	ActorEmail   string    `json:"actorEmail"`
	SubjectID    string    `json:"subjectId"`
	SubjectEmail string    `json:"subjectEmail"`
	CreatedAt    time.Time `json:"createdAt"`
}

func Email(s string) (string, error) {
	s = strings.ToLower(strings.TrimSpace(s))
	a, err := mail.ParseAddress(s)
	if err != nil || a.Address != s || len(s) > 254 || !strings.Contains(s, "@") {
		return "", ErrInvalid
	}
	return s, nil
}

func Validate(p Profile) (Profile, error) {
	p.FirstName = strings.TrimSpace(p.FirstName)
	p.LastName = strings.TrimSpace(p.LastName)
	p.IIN = strings.TrimSpace(p.IIN)
	if p.FirstName == "" || p.LastName == "" || utf8.RuneCountInString(p.FirstName) > 80 ||
		utf8.RuneCountInString(p.LastName) > 80 {
		return p, ErrInvalid
	}
	if p.IIN != "" {
		if len(p.IIN) != 12 {
			return p, ErrInvalid
		}
		for _, c := range p.IIN {
			if c < '0' || c > '9' {
				return p, ErrInvalid
			}
		}
	}
	normalize := func(items []string) ([]string, bool) {
		if len(items) > 50 {
			return nil, false
		}
		result := make([]string, 0, len(items))
		seen := map[string]bool{}
		for _, item := range items {
			item = strings.TrimSpace(item)
			if item == "" || utf8.RuneCountInString(item) > 160 {
				return nil, false
			}
			key := strings.ToLower(item)
			if !seen[key] {
				result = append(result, item)
				seen[key] = true
			}
		}
		return result, true
	}
	var ok bool
	if p.Medicines, ok = normalize(p.Medicines); !ok {
		return p, ErrInvalid
	}
	if p.Conditions, ok = normalize(p.Conditions); !ok {
		return p, ErrInvalid
	}
	if !p.ShareHealth && (p.IIN != "" || len(p.Medicines) > 0 || len(p.Conditions) > 0) {
		return p, ErrInvalid
	}
	return p, nil
}
