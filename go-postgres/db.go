package main

import (
	"context"
	"database/sql"
	"fmt"
	"os"

	_ "github.com/jackc/pgx/v5/stdlib"
)

// openDB connects using MORARIX_DB_CONNECTION_STRING — the env var
// morarix up writes into .env.morarix for the "db" dependency declared in
// morarix.graph.json. See loadDotEnv for how that file gets into the
// process environment.
func openDB() (*sql.DB, error) {
	connStr := os.Getenv("MORARIX_DB_CONNECTION_STRING")
	if connStr == "" {
		return nil, fmt.Errorf("MORARIX_DB_CONNECTION_STRING is not set — run `morarix up` first (see README.md)")
	}
	return sql.Open("pgx", connStr)
}

func ensureSchema(ctx context.Context, db *sql.DB) error {
	_, err := db.ExecContext(ctx, `
		CREATE TABLE IF NOT EXISTS widgets (
			id SERIAL PRIMARY KEY,
			name TEXT NOT NULL
		)
	`)
	return err
}
