package favorite

import (
	"errors"
	"testing"
)

func TestValidate(t *testing.T) {
	p, err := Validate(Payload{MedicineID: "93F37A2A-62F8-47C1-8933-E2CC986174AA"})
	if err != nil {
		t.Fatalf("expected valid uuid, got %v", err)
	}
	if p.MedicineID != "93f37a2a-62f8-47c1-8933-e2cc986174aa" {
		t.Fatalf("expected normalized lowercase uuid, got %q", p.MedicineID)
	}
	if _, err := Validate(Payload{MedicineID: "not-a-uuid"}); !errors.Is(err, ErrInvalid) {
		t.Fatalf("expected ErrInvalid, got %v", err)
	}
}
