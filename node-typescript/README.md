# node-typescript example

A TypeScript/Express service backed by **three** dependencies — Postgres,
Redis, and S3 (LocalStack) — showing a graph that grew past what a single
`morarix init` run scaffolds.

`morarix.graph.json` started from `morarix init` the same way
[../go-postgres](../go-postgres) did: the scaffolded entry's `id` was
renamed to `db` and `required_env_vars` set to
`MORARIX_DB_CONNECTION_STRING`. From there it was hand-edited twice more —
once to add the `cache` (`redis`) dependency the widgets-list endpoint
needed for cache-aside reads, and once to add the `assets` (`s3`)
dependency for uploading/downloading a widget's spec file, including a
`resource.bucket_name` so `morarix up` creates the `widget-assets` bucket
itself instead of the app having to do it. `morarix init` never scaffolds
more than one dependency at a time — every dependency beyond the first one
in this graph was added by hand, same as any real service's graph grows
over time.

There are no `seed_files` declared here, so — like go-postgres, and unlike
node-postgres — the app still creates its own `widgets` table on startup
(`ensureSchema()` in `src/db.ts`).

## The dotenv bridge

`src/db.ts` is the only module that talks to Postgres, Redis, or S3
directly. At the top it does:

```ts
dotenv.config({ path: ".env.morarix" });
```

`.env.morarix` is the file `morarix up` writes and is never committed or
hand-edited. Because `pg` and `ioredis` both parse `postgres://`/`redis://`
URIs natively, `db.ts` connects with
`MORARIX_DB_CONNECTION_STRING`/`MORARIX_CACHE_CONNECTION_STRING` directly
rather than assembling a connection from the discrete host/port/user/
password vars morarix also writes. S3 has no `_CONNECTION_STRING` at all —
only `MORARIX_ASSETS_HOST`/`MORARIX_ASSETS_PORT` exist for an `s3`
dependency — so `db.ts` builds the LocalStack endpoint URL by hand and
authenticates with LocalStack's conventional dummy static credentials
(`test`/`test`; nothing is actually verified against them).

## Run it

```
morarix up                    # from this directory — provisions Postgres, Redis, and LocalStack S3, writes .env.morarix
npm install
npm run build && npm start    # compiles to dist/ and serves on :3000
# — or, skip the build step during development:
npm run dev                   # runs src/server.ts directly via ts-node
```

```
curl -X POST localhost:3000/widgets -d '{"name":"gizmo"}' -H 'content-type: application/json'
curl localhost:3000/widgets                                     # first call misses the cache, second is served from Redis
curl -X PUT localhost:3000/widgets/1/spec -d 'handle with care' -H 'content-type: text/plain'
curl localhost:3000/widgets/1/spec                               # reads the spec back from S3
```

```
morarix down                  # tears the containers down when you're done
```

## Test it

```
morarix up
npm install
npm test                      # vitest run
morarix down
```

`npm test` runs both `test/widgets.test.ts` and `test/api.test.ts` against
the real, live Postgres/Redis/LocalStack containers morarix provisioned —
no mocking, no fixtures beyond `ensureSchema()`. This mirrors the two-layer
split from the usage guide's testing philosophy (see
`morarix-docs/docs/usage-guide.md`, sections 3–4):

- **Layer 1 — `test/widgets.test.ts`**: talks to the `pg` pool, the
  `ioredis` client, and the `@aws-sdk/client-s3` client directly. Proves
  each dependency is reachable and that the data-access logic itself is
  correct — a Postgres insert+select, a Redis `SETEX`/`GET`, an S3
  `PutObject`/`GetObject` round-trip. Nothing in `src/app.ts` ever runs.
- **Layer 2 — `test/api.test.ts`**: talks to the real Express app via
  `supertest(app)` — real HTTP requests and JSON/text DTOs, no mocked
  dependency anywhere. This is the layer that actually proves routing,
  the cache-aside wiring (asserting two consecutive `GET /widgets` calls
  return identical data, and that a `POST /widgets` invalidates the
  cache), and the spec upload/download round-trip through S3 are all
  correctly stitched together — exactly what a Layer 1 test or a mocked
  unit test can't catch, because neither one goes through the HTTP layer
  and its real dependencies at once.
