# python-fastapi example

A FastAPI service backed by Postgres, Redis, and S3 (via LocalStack),
showing a from-scratch onboarding path that goes beyond a single
dependency: `morarix init` scaffolds `morarix.graph.json` with just the
Postgres entry a plain `init` run detects, and the `cache` (Redis) and
`assets` (S3) dependencies were added by hand afterward — the same
`id`/`type`/`fidelity` shape as the scaffolded `db` entry, just for
dependencies `init` has no way to infer on its own.

`morarix.graph.json` declares no `seed_files`, so — like go-postgres, and
unlike node-postgres — the app creates its own `widgets` table on startup
(`app/db.py`'s `ensure_schema()`, called from `app/main.py`'s FastAPI
`lifespan` hook). It's the same pattern as go-postgres/db.go's
`ensureSchema()`, just written against `psycopg` instead of
`database/sql`.

Nothing in `app/` is Morarix-aware beyond reading `.env.morarix`.
`app/config.py` is this example's equivalent of `env.go` in go-postgres and
`dotenv.config()` in node-postgres: `from dotenv import load_dotenv;
load_dotenv(".env.morarix")`, using `python-dotenv` — the
ecosystem-standard package — instead of hand-rolling a parser (Python has
this solved). `app/db.py`, `app/cache.py`, and `app/storage.py` are the
only modules that build a Postgres connection, a Redis client, and an S3
client, respectively; every other module goes through them.

One wrinkle specific to the `assets` dependency: `type: s3` has no
`MORARIX_ASSETS_CONNECTION_STRING` at all — only `MORARIX_ASSETS_HOST` and
`MORARIX_ASSETS_PORT` exist for S3, since there's no single URI form that
covers bucket + path-style addressing + dummy credentials the way a
Postgres/Redis connection string does. `app/storage.py` builds the
LocalStack endpoint URL itself from host/port and authenticates with
LocalStack's conventional dummy static credentials
(`test`/`test`) — there's nothing real to leak, since it's a local
container. The `widget-assets` bucket itself is created by Morarix's own
provisioning (the `resource.bucket_name` in `morarix.graph.json`) before
the app ever runs; `storage.py` never issues a `CreateBucket` call.

## The business logic

- `POST /widgets` — insert a row, return the created widget as `201`, and
  invalidate the cached list (`DEL widgets:list`) so a stale snapshot
  doesn't linger.
- `GET /widgets` — cache-aside via Redis: check `widgets:list` first; on a
  hit, return the cached JSON body verbatim (no Postgres round-trip at
  all); on a miss, query Postgres, `SETEX widgets:list 30 <json>`, then
  return it.
- `PUT /widgets/{id}/spec` — upload a raw-text spec to the `widget-assets`
  bucket at `widgets/{id}/spec.txt`; `404` if the widget id doesn't exist
  in Postgres.
- `GET /widgets/{id}/spec` — fetch that object back; `404` if the widget
  doesn't exist or nothing's been uploaded yet.

## Run it

```
morarix up                       # provisions Postgres, Redis, and LocalStack S3; writes .env.morarix
python -m venv .venv && .venv/Scripts/activate   # or source .venv/bin/activate on macOS/Linux
pip install -r requirements.txt
uvicorn app.main:app             # serves on :8000
```

```
curl -X POST localhost:8000/widgets -d '{"name":"gizmo"}' -H 'content-type: application/json'
curl localhost:8000/widgets                                   # miss, then a 30s-cached hit on repeat
curl -X PUT localhost:8000/widgets/1/spec -d 'spec text here' -H 'content-type: text/plain'
curl localhost:8000/widgets/1/spec
```

```
morarix down                     # tears the containers down when you're done
```

## Test it

```
morarix up
pip install -r requirements.txt
pytest
morarix down
```

`pytest` runs both `tests/test_data_access.py` and `tests/test_api.py`
against the real Postgres, Redis, and LocalStack S3 containers morarix
provisioned — no mocking, no fixtures beyond what `morarix.graph.json`
declares. This mirrors the Layer 1 / Layer 2 split from the usage guide's
testing philosophy (see `usage-guide.md` sections 3-4 in `morarix-docs` for
the general version):

- **Layer 1** (`tests/test_data_access.py`) talks to the `psycopg`
  connection, the `redis` client, and the `boto3` S3 client directly —
  insert-then-list against Postgres, a `SETEX`/`GET` round-trip against
  Redis, and a `put_object`/`get_object` round-trip against S3. It proves
  each dependency is reachable and behaves as expected, but never invokes
  a single FastAPI route.
- **Layer 2** (`tests/test_api.py`) talks to the app's real HTTP routes via
  FastAPI's `TestClient` (Starlette's test client, backed by `httpx`) —
  real JSON request/response bodies, real `text/plain` uploads. It's the
  layer that actually proves routing, DTO serialization, and the
  cache-aside/S3-existence-check wiring in `app/main.py` are correct
  end-to-end, including asserting that two consecutive `GET /widgets`
  calls return identical bodies (the cache-hit path) and that a spec
  upload is retrievable through the API afterward — bugs Layer 1 can't
  catch, since it never goes through the HTTP layer at all.
