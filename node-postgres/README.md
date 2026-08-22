# node-postgres example

Demonstrates migrating an existing Dockerized Node.js service to Morarix
via `morarix import compose`, plus Morarix's schema/seed-data provisioning.

`docker-compose.yml` and `Dockerfile` are what the team already had before
adopting Morarix: the app and its Postgres dependency, both containerized
and wired together by hand. They're kept here only to show where
`morarix.graph.json` came from — `morarix up`/`down` never touch them; the
app now runs as a native local process instead, and Morarix drives its own
generated compose file under `.morarix/`.

`morarix.graph.json` was generated with a single command:

```
morarix import compose
```

which read `docker-compose.yml`, skipped the `app` service (it has no
`image:` — it's `build: .`, not a pullable dependency), and produced one
`postgres` dependency for `db`. The only hand-edit afterward was adding
`seed_files`, pointing at `seed/schema.sql` and `seed/seed_data.sql` — from
that point on, `morarix up` creates the `widgets` table and inserts two
rows itself, every run. `db.js` has no `ensureSchema()`/`CREATE TABLE` at
all; there's nothing for the app to bootstrap.

## Run it

```
morarix up          # provisions Postgres, applies seed_files, writes .env.morarix
npm install
npm start            # serves on :3000
```

```
curl localhost:3000/widgets     # sprocket, gizmo — already there, no setup step
curl -X POST localhost:3000/widgets -d '{"name":"cog"}' -H 'content-type: application/json'
```

```
morarix down         # tears the container down when you're done
```

## Test it

```
morarix up
npm install
npm test              # node's built-in test runner, no Morarix-specific test code
morarix down
```

`npm test` runs both `test/widgets.test.js` and `test/api.test.js` against
the real, already-seeded Postgres container morarix provisioned — no
mocking, no fixture setup in either test file. `widgets.test.js` talks to
the `pg` pool directly (data-access layer); `api.test.js` talks to the
app's actual HTTP routes with real JSON request/response DTOs, using
Node's built-in `fetch` (no new dependency) — the layer that proves
routing and serialization are wired correctly, which the DB-layer test
alone doesn't cover.
