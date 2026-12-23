package doselog

import (
	"errors"
	"testing"
)

func strPtr(s string) *string { return &s }

func TestValidate(t *testing.T) {
	parsed, err := Validate(Payload{
		ScheduleID:    "A11CA360-A6E8-43EA-919C-72ECB77D8E1B",
		ScheduledAt:   "2026-12-21T09:00:00+05:00",
		ActualTakenAt: strPtr("2026-12-21T09:05:00+05:00"),
		Status:        "TAKEN",
	})
	if err != nil {
		t.Fatalf("expected valid dose log, got %v", err)
	}
	if parsed.Status != "taken" || parsed.ScheduleID != "a11ca360-a6e8-43ea-919c-72ecb77d8e1b" {
		t.Fatalf("unexpected normalization: %+v", parsed)
	}
	if parsed.ScheduledAt.Hour() != 4 || parsed.ActualTakenAt == nil {
		t.Fatalf("expected UTC conversion: %+v", parsed)
	}

	for _, tc := range []Payload{
		{ScheduleID: "bad", ScheduledAt: "2026-12-21T09:00:00Z", Status: "taken"},
		{ScheduleID: "a11ca360-a6e8-43ea-919c-72ecb77d8e1b", ScheduledAt: "not-a-time", Status: "taken"},
		{ScheduleID: "a11ca360-a6e8-43ea-919c-72ecb77d8e1b", ScheduledAt: "2026-12-21T09:00:00Z", Status: "unknown"},
		{ScheduleID: "a11ca360-a6e8-43ea-919c-72ecb77d8e1b", ScheduledAt: "2026-12-21T09:00:00Z", ActualTakenAt: strPtr("bad"), Status: "taken"},
	} {
		if _, err := Validate(tc); !errors.Is(err, ErrInvalid) {
			t.Fatalf("expected ErrInvalid for %+v, got %v", tc, err)
		}
	}
}
