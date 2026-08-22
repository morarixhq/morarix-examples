package main

// Demonstrates the point of Morarix: this test uses Go's standard "testing"
// package and knows nothing about Docker or containers. It only reads the
// connection info morarix up already wrote to .env.morarix.

import (
	"context"
	"testing"
)

func TestWidgetsRoundTrip(t *testing.T) {
	if err := loadDotEnv(".env.morarix"); err != nil {
		t.Fatalf("loading .env.morarix (run `morarix up` first): %v", err)
	}

	db, err := openDB()
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()

	ctx := context.Background()
	if err := ensureSchema(ctx, db); err != nil {
		t.Fatalf("preparing schema: %v", err)
	}

	var id int
	var name string
	err = db.QueryRowContext(ctx,
		"INSERT INTO widgets (name) VALUES ($1) RETURNING id, name",
		"gizmo",
	).Scan(&id, &name)
	if err != nil {
		t.Fatalf("insert: %v", err)
	}
	if name != "gizmo" {
		t.Fatalf("expected name %q, got %q", "gizmo", name)
	}

	err = db.QueryRowContext(ctx, "SELECT name FROM widgets WHERE id = $1", id).Scan(&name)
	if err != nil {
		t.Fatalf("select: %v", err)
	}
	if name != "gizmo" {
		t.Fatalf("expected name %q, got %q", "gizmo", name)
	}
}
