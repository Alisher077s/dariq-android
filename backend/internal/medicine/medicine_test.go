package medicine

import (
	"errors"
	"strings"
	"testing"
)

func TestValidate(t *testing.T) {
	valid, err := Validate(Payload{
		SourceMedicineID: " fda-example-1 ",
		Name:             " Example Relief ",
		Generic:          "SyntheticCompound",
	})
	if err != nil {
		t.Fatalf("expected valid payload, got %v", err)
	}
	if valid.Name != "Example Relief" || valid.SourceMedicineID != "fda-example-1" {
		t.Fatalf("expected trimmed fields, got %+v", valid)
	}
	if valid.Source != "OPEN_FDA" {
		t.Fatalf("missing source must default to OpenFDA, got %q", valid.Source)
	}
	kz, err := Validate(Payload{Name: "Example KZ", Source: "KAZAKHSTAN_REGISTER", Form: " tablets ", RegistrationNumber: " KZ-123 "})
	if err != nil || kz.Form != "tablets" || kz.RegistrationNumber != "KZ-123" {
		t.Fatalf("Kazakhstan registry fields were not normalized: %+v, %v", kz, err)
	}
	if _, err := Validate(Payload{Name: "bad source", Source: "OTHER"}); !errors.Is(err, ErrInvalid) {
		t.Fatalf("unknown source must fail: %v", err)
	}
	if _, err := Validate(Payload{Name: "   "}); !errors.Is(err, ErrInvalid) {
		t.Fatalf("empty name must fail: %v", err)
	}
	if _, err := Validate(Payload{Name: strings.Repeat("a", 201)}); !errors.Is(err, ErrInvalid) {
		t.Fatalf("oversized name must fail: %v", err)
	}
	if _, err := Validate(Payload{Name: "ok", SourceMedicineID: strings.Repeat("x", 129)}); !errors.Is(err, ErrInvalid) {
		t.Fatalf("oversized source id must fail: %v", err)
	}
}
