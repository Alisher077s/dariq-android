package schedule

import (
	"errors"
	"testing"
)

func strPtr(s string) *string { return &s }

func TestValidate(t *testing.T) {
	base := Payload{
		MedicineID: "93f37a2a-62f8-47c1-8933-e2cc986174aa",
		DosageText: " 1 synthetic tablet ",
		Hour:       9,
		Minute:     30,
		Weekdays:   []int{5, 1, 5},
		StartDate:  "2026-12-21",
		EndDate:    strPtr("2026-12-31"),
		Enabled:    true,
		ZoneID:     "Asia/Almaty",
	}
	got, err := Validate(base)
	if err != nil {
		t.Fatalf("expected valid schedule, got %v", err)
	}
	if got.DosageText != "1 synthetic tablet" {
		t.Fatalf("dosage not trimmed: %q", got.DosageText)
	}
	if len(got.Weekdays) != 2 || got.Weekdays[0] != 1 || got.Weekdays[1] != 5 {
		t.Fatalf("weekdays not deduplicated/sorted: %v", got.Weekdays)
	}

	cases := []struct {
		name   string
		mutate func(*Payload)
	}{
		{"bad medicine uuid", func(p *Payload) { p.MedicineID = "bad" }},
		{"empty dosage", func(p *Payload) { p.DosageText = "   " }},
		{"hour too high", func(p *Payload) { p.Hour = 24 }},
		{"hour negative", func(p *Payload) { p.Hour = -1 }},
		{"minute too high", func(p *Payload) { p.Minute = 60 }},
		{"empty weekdays", func(p *Payload) { p.Weekdays = nil }},
		{"weekday zero", func(p *Payload) { p.Weekdays = []int{0} }},
		{"weekday eight", func(p *Payload) { p.Weekdays = []int{8} }},
		{"bad start date", func(p *Payload) { p.StartDate = "21-12-2026" }},
		{"end before start", func(p *Payload) { p.EndDate = strPtr("2026-12-20") }},
		{"bad timezone", func(p *Payload) { p.ZoneID = "Mars/Olympus" }},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			p := base
			p.Weekdays = append([]int(nil), base.Weekdays...)
			tc.mutate(&p)
			if _, err := Validate(p); !errors.Is(err, ErrInvalid) {
				t.Fatalf("expected ErrInvalid, got %v", err)
			}
		})
	}
}
