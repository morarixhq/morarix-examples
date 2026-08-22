package main

import (
	"context"
	"database/sql"
	"encoding/json"
	"log"
	"net/http"
)

type widget struct {
	ID   int    `json:"id"`
	Name string `json:"name"`
}

func main() {
	// .env.morarix may already be loaded into the shell environment by the
	// engineer's own tooling; if not, load it directly. Harmless either way.
	_ = loadDotEnv(".env.morarix")

	db, err := openDB()
	if err != nil {
		log.Fatal(err)
	}
	defer db.Close()

	ctx := context.Background()
	if err := ensureSchema(ctx, db); err != nil {
		log.Fatalf("preparing schema: %v", err)
	}

	log.Println("go-postgres example listening on :3000")
	log.Fatal(http.ListenAndServe(":3000", newMux(db)))
}

// newMux builds the app's routes. Factored out of main so api_test.go can
// exercise the real HTTP layer via httptest.NewServer without going
// through main's network listener.
func newMux(db *sql.DB) http.Handler {
	mux := http.NewServeMux()

	mux.HandleFunc("/health", func(w http.ResponseWriter, r *http.Request) {
		if err := db.PingContext(r.Context()); err != nil {
			http.Error(w, err.Error(), http.StatusServiceUnavailable)
			return
		}
		w.Header().Set("content-type", "application/json")
		json.NewEncoder(w).Encode(map[string]string{"status": "ok"})
	})

	mux.HandleFunc("/widgets", func(w http.ResponseWriter, r *http.Request) {
		switch r.Method {
		case http.MethodGet:
			rows, err := db.QueryContext(r.Context(), "SELECT id, name FROM widgets ORDER BY id")
			if err != nil {
				http.Error(w, err.Error(), http.StatusInternalServerError)
				return
			}
			defer rows.Close()

			var widgets []widget
			for rows.Next() {
				var wgt widget
				if err := rows.Scan(&wgt.ID, &wgt.Name); err != nil {
					http.Error(w, err.Error(), http.StatusInternalServerError)
					return
				}
				widgets = append(widgets, wgt)
			}
			w.Header().Set("content-type", "application/json")
			json.NewEncoder(w).Encode(widgets)

		case http.MethodPost:
			var body struct {
				Name string `json:"name"`
			}
			if err := json.NewDecoder(r.Body).Decode(&body); err != nil || body.Name == "" {
				http.Error(w, "name is required", http.StatusBadRequest)
				return
			}
			var wgt widget
			err := db.QueryRowContext(r.Context(),
				"INSERT INTO widgets (name) VALUES ($1) RETURNING id, name",
				body.Name,
			).Scan(&wgt.ID, &wgt.Name)
			if err != nil {
				http.Error(w, err.Error(), http.StatusInternalServerError)
				return
			}
			w.Header().Set("content-type", "application/json")
			w.WriteHeader(http.StatusCreated)
			json.NewEncoder(w).Encode(wgt)

		default:
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		}
	})

	return mux
}
