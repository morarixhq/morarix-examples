# dotnet-minimal-api example

An ASP.NET Core Minimal API service backed by Postgres, Redis, and S3
(via LocalStack) — a "widgets" service like [../go-postgres](../go-postgres)
and [../node-postgres](../node-postgres), extended with a Redis cache-aside
read path and an S3-backed file upload/download, to show a graph with more
than one dependency `fidelity: real` type side by side.

`morarix.graph.json` started from `morarix init` — which, given just a
Postgres dependency, would scaffold the same single `db` entry the
go-postgres example has — then was hand-edited to add the `cache` (`redis`)
and `assets` (`s3`) entries beyond what that single-Postgres `init` run
would produce. The `assets` entry also carries a `resource.bucket_name`
block, so `morarix up` creates the `widget-assets` bucket itself; nothing
in this app ever calls `CreateBucket`. Like go-postgres and unlike
node-postgres, this graph declares no `seed_files`, so `Db.EnsureSchemaAsync`
creates the `widgets` table itself on startup — see `Db.cs`.

Nothing else in this directory is Morarix-aware. `MorarixEnv.cs` is a
~40-line stand-in for what `dotenv`/`python-dotenv` does in other
languages (and exactly what `env.go`'s `loadDotEnv` does in go-postgres):
it reads `.env.morarix` (the file `morarix up` writes) into the process
environment. It runs as the very first line of `Program.cs`, before
`WebApplication.CreateBuilder` — so ASP.NET Core's own environment-variable
configuration provider, and every plain `Environment.GetEnvironmentVariable`
call in `Db.cs`/`Cache.cs`/`Storage.cs`, see the values with no extra
config layer in between.

A note on the env vars themselves: this graph declares Postgres and Redis
as discrete `MORARIX_DB_HOST` / `MORARIX_DB_PORT` / `MORARIX_DB_DATABASE` /
`MORARIX_DB_USER` / `MORARIX_DB_PASSWORD` and `MORARIX_CACHE_HOST` /
`MORARIX_CACHE_PORT` vars — no `MORARIX_DB_CONNECTION_STRING` or
`MORARIX_CACHE_CONNECTION_STRING` exist for this graph. `Db.cs` builds the
Npgsql connection string from the discrete parts via
`NpgsqlConnectionStringBuilder` (Npgsql's format isn't a `postgres://` URI,
so there's nothing to parse); `Cache.cs` builds `host:port` by hand for
`ConnectionMultiplexer.Connect` (StackExchange.Redis doesn't parse
`redis://` URLs either). `assets` (`s3`) gets no connection-string var and
no credential vars at all — per Morarix's schema, S3 dependencies only ever
get host/port — so `Storage.cs` builds `http://{host}:{port}` as the
LocalStack endpoint URL itself and authenticates with LocalStack's
conventional dummy static credentials (`test`/`test`).

## API

- `POST /widgets` — `{"name": "..."}` → `201` with `{"id": ..., "name": "..."}`.
  Invalidates the cached widget list.
- `GET /widgets` — the full widget list, cache-aside via Redis: a hit on
  `widgets:list` returns the cached JSON verbatim; a miss queries Postgres,
  caches the result for 30s, then returns it.
- `PUT /widgets/{id}/spec` — raw `text/plain` body → uploads it to the
  `widget-assets` bucket at `widgets/{id}/spec.txt`. `404` if the widget
  doesn't exist.
- `GET /widgets/{id}/spec` — returns that object's raw text. `404` if the
  widget doesn't exist or the object was never uploaded.

## Run it

```
morarix up          # from this directory — provisions Postgres, Redis, and
                      # LocalStack S3 (with the widget-assets bucket already
                      # created), writes .env.morarix
dotnet run           # serves on :5000/:5001 (or whatever ASP.NET Core's
                      # default launch profile picks — see the console output)
```

```
curl -X POST localhost:5000/widgets -d '{"name":"gizmo"}' -H 'content-type: application/json'
curl localhost:5000/widgets
curl localhost:5000/widgets                      # second call — served from Redis

curl -X PUT localhost:5000/widgets/1/spec -d 'dimensions: 10x10x5' -H 'content-type: text/plain'
curl localhost:5000/widgets/1/spec
```

```
morarix down         # tears the containers down when you're done
```

## Test it

```
morarix up
dotnet test tests/
morarix down
```

(`dotnet test tests/` rather than a bare `dotnet test`: this directory has
two project files — the app itself and `tests/dotnet-minimal-api.Tests.csproj`
— so the test project is addressed explicitly rather than via a `.sln`.)

`dotnet test tests/` runs both `DataAccessTests.cs` and `ApiTests.cs`
against the real Postgres, Redis, and LocalStack S3 containers morarix
provisioned — no mocking, no `docker-compose.yml` in this repo at all, same
as go-postgres and node-postgres. Per the Morarix usage guide's testing
philosophy (sections 3–4):

- **`DataAccessTests` (Layer 1)** talks to `Db`, `Cache`, and `Storage`
  directly — the same connection-building helpers `Program.cs` uses — to
  prove the data-access layer itself (inserts/queries, cache set/get/
  invalidate, S3 put/get) is correct. It never invokes the app's HTTP
  routing at all.
- **`ApiTests` (Layer 2)** boots the real app in-process with
  `WebApplicationFactory<Program>` and calls its actual HTTP routes with
  real JSON/text request and response bodies — the layer that proves
  routing, DTO serialization, and the wiring between a handler and its real
  dependency all work end-to-end, including asserting the cache-hit path
  (two consecutive `GET /widgets` calls return identical bodies) and a full
  spec upload-then-download round trip through the API. This is exactly
  what a mocked unit test can't catch, and exactly what Layer 1 skips,
  since it never goes through the HTTP layer.

Both test classes call `MorarixEnv.Load` before anything else — see
`tests/TestEnv.cs` for why they don't just pass a bare `".env.morarix"`
like `Program.cs` does: `dotnet test`'s working directory is the test
project's build output, not this directory, so `TestEnv` walks up from
there to find `morarix.graph.json` and loads `.env.morarix` alongside it.
