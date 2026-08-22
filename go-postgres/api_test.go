package main

// The complementary layer to main_test.go: that file talks to the *sql.DB
// directly, this one talks to the app's real HTTP routes and DTOs (JSON
// request/response bodies) via httptest. This is what actually proves the
// app's routing and serialization are wired correctly to the real, live
// Postgres dependency morarix up already provisioned — a mocked unit test
// can't catch these bugs, and a DB-layer test skips the HTTP layer
// entirely.

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestAPIWidgetsRoundTrip(t *testing.T) {
	if err := loadDotEnv(".env.morarix"); err != nil {
		t.Fatalf("loading .env.morarix (run `morarix up` first): %v", err)
	}

	db, err := openDB()
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()

	if err := ensureSchema(context.Background(), db); err != nil {
		t.Fatalf("preparing schema: %v", err)
	}

	srv := httptest.NewServer(newMux(db))
	defer srv.Close()

	healthResp, err := http.Get(srv.URL + "/health")
	if err != nil {
		t.Fatal(err)
	}
	if healthResp.StatusCode != http.StatusOK {
		t.Fatalf("GET /health: expected 200, got %d", healthResp.StatusCode)
	}

	createBody, _ := json.Marshal(map[string]string{"name": "widget-api"})
	createResp, err := http.Post(srv.URL+"/widgets", "application/json", bytes.NewReader(createBody))
	if err != nil {
		t.Fatal(err)
	}
	if createResp.StatusCode != http.StatusCreated {
		t.Fatalf("POST /widgets: expected 201, got %d", createResp.StatusCode)
	}
	var dto widget
	if err := json.NewDecoder(createResp.Body).Decode(&dto); err != nil {
		t.Fatal(err)
	}
	if dto.Name != "widget-api" {
		t.Fatalf("expected name %q, got %q", "widget-api", dto.Name)
	}
	if dto.ID == 0 {
		t.Fatal("expected a non-zero id")
	}

	rejectedResp, err := http.Post(srv.URL+"/widgets", "application/json", bytes.NewReader([]byte("{}")))
	if err != nil {
		t.Fatal(err)
	}
	if rejectedResp.StatusCode != http.StatusBadRequest {
		t.Fatalf("POST /widgets with no name: expected 400, got %d", rejectedResp.StatusCode)
	}
}
