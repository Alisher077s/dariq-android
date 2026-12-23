package sync

import (
	"os"
	"testing"

	"github.com/Alisher077s/dariq-android/backend/internal/schedule"
)

func TestContractFixtureCompatibility(t *testing.T) {
	raw, err := os.ReadFile("../../testdata/sync_contract_example.json")
	if err != nil {
		t.Fatal(err)
	}
	var req Request
	if err := decodeStrictRaw(raw, &req); err != nil {
		t.Fatalf("contract fixture failed strict decode: %v", err)
	}
	if len(req.Operations) != 1 {
		t.Fatalf("expected 1 operation, got %d", len(req.Operations))
	}
	op := req.Operations[0]
	if op.EntityType != EntitySchedule {
		t.Fatalf("unexpected entityType %q", op.EntityType)
	}
	var pl schedule.Payload
	if err := decodeStrictRaw(op.Payload, &pl); err != nil {
		t.Fatalf("schedule payload failed strict decode: %v", err)
	}
	if _, err := schedule.Validate(pl); err != nil {
		t.Fatalf("schedule payload validation failed: %v", err)
	}
}
