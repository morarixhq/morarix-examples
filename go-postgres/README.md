# go-postgres example

A minimal Go HTTP service backed by Postgres, showing the from-scratch
onboarding path: `morarix init` scaffolds `morarix.graph.json` directly —
there's no pre-existing `docker-compose.yml` to import here (see
[../node-postgres](../node-postgres) for that path instead).

`morarix.graph.json` was generated with `morarix init`, then hand-edited:
the scaffolded entry's `id` was renamed from `example-postgres` to `db`,
and `required_env_vars` updated to `MORARIX_DB_CONNECTION_STRING`. It
declares one dependency — a `postgres` database at `fidelity: real` — with
no `seed_files`, so unlike the node-postgres example, `db.go`'s
`ensureSchema()` still creates the `widgets` table itself on startup. Both
are legitimate: declare `seed_files` and let Morarix own schema/data, or
keep bootstrapping it in the app — Morarix doesn't force either.

Nothing else in this directory is Morarix-aware; `env.go` is a ~20-line
stand-in for what `dotenv`/`python-dotenv` does in other languages, reading
`.env.morarix` (the file `morarix up` writes) into the process
environment.

## Run it

```
morarix up          # from this directory — provisions Postgres, writes .env.morarix
go run .             # serves on :3000
```

```
curl -X POST localhost:3000/widgets -d '{"name":"gizmo"}' -H 'content-type: application/json'
curl localhost:3000/widgets
```

```
morarix down         # tears the container down when you're done
```

## Test it

```
morarix up
go test ./...        # standard `testing` package, no Morarix-specific test code
morarix down
```

`go test ./...` runs both `main_test.go` and `api_test.go` against the
real Postgres container morarix provisioned — no mocking, no
`docker-compose.yml` in this repo at all. `main_test.go` talks to the
`*sql.DB` directly (data-access layer); `api_test.go` talks to the app's
actual HTTP routes via `httptest.NewServer` with real JSON request/response
DTOs (stdlib only, no new dependency) — the layer that proves routing and
serialization are wired correctly, which the DB-layer test alone doesn't
cover.
