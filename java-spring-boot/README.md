# java-spring-boot example

A minimal Spring Boot HTTP service backed by Postgres, Redis, and S3
(LocalStack), showing a service with more than one dependency and more
than one `fidelity`-style client to build: plain JDBC via `JdbcTemplate`
(no ORM), a synchronous Redis client (`jedis`), and an S3 client (AWS SDK
v2, pointed at LocalStack).

`morarix.graph.json` was generated with `morarix init` — same
from-scratch path as [../go-postgres](../go-postgres) — then hand-edited
twice: the scaffolded single-Postgres entry's `id` was renamed to `db`
with discrete `required_env_vars` (host/port/database/user/password,
deliberately not a single connection string — see below), and two more
dependencies were added by hand that `init` never scaffolds on its own: a
`redis` cache (`id: cache`) and an `s3` bucket (`id: assets`, with a
`resource.bucket_name` so `morarix up` creates the `widget-assets` bucket
itself instead of the app having to). All three are `fidelity: real` and
declare no `seed_files`, so — like go-postgres, and unlike
[../node-postgres](../node-postgres) — this app creates its own `widgets`
table on startup (`WidgetRepository`'s `ensureSchema()`).

Nothing in `src/main/java` beyond `MorarixEnv` and `MorarixEnvInitializer`
is Morarix-aware. `MorarixEnv` is a ~50-line stand-in for what `env.go`
does in go-postgres and `dotenv` does in node-postgres: it reads
`.env.morarix` (the file `morarix up` writes) and copies each `KEY=VALUE`
line into the JVM's system properties. `AppConfig` then builds the
Postgres/Redis/S3 clients by reading those system properties directly
(`System.getProperty("MORARIX_DB_HOST")`, etc.) — deliberately not
Spring's `@Value`/`application.properties` binding, so the path from
`.env.morarix` to a live client stays as close to `env.go`'s
`os.Getenv` calls as Spring allows. `MorarixEnvInitializer` exists only so
the test classes get the same "load before anything connects" guarantee
that `Application.main()` gets for free by calling `MorarixEnv.load(...)`
as its first line.

Per the graph above, `db` and `cache` only have discrete host/port/etc
env vars declared (no `MORARIX_DB_CONNECTION_STRING` /
`MORARIX_CACHE_CONNECTION_STRING`), so `AppConfig` builds the Postgres
JDBC URL (`jdbc:postgresql://<host>:<port>/<database>`) and the Jedis
client (host + port, `.auth(password)` only if a cache password is
actually set) from those pieces itself. `assets` (S3/LocalStack) never
has credentials of its own — `AppConfig.s3Client()` uses LocalStack's
conventional dummy static credentials (`test`/`test`) and
`forcePathStyle(true)`, which LocalStack's S3 addressing requires.

## Run it

```
morarix up                    # provisions Postgres, Redis, and LocalStack S3; writes .env.morarix
mvn spring-boot:run            # serves on :3000
```

```
curl -X POST localhost:3000/widgets -d '{"name":"gizmo"}' -H 'content-type: application/json'
curl localhost:3000/widgets                                   # cache-aside: first call misses, populates Redis
curl localhost:3000/widgets                                   # second call: served straight from the cache
curl -X PUT localhost:3000/widgets/1/spec -d 'spec text' -H 'content-type: text/plain'
curl localhost:3000/widgets/1/spec
```

```
morarix down                   # tears the containers down when you're done
```

## Test it

```
morarix up
mvn test
morarix down
```

`mvn test` runs both `DataAccessTest` and `ApiTest` against the real
Postgres, Redis, and LocalStack S3 containers morarix provisioned — no
mocking, no `docker-compose.yml` in this repo at all. Per the usage
guide's testing philosophy ([usage-guide.md](https://github.com/morarixhq/morarix-docs/blob/main/docs/usage-guide.md#3-testing-philosophy--the-three-layers)):

- **`DataAccessTest`** is the Layer 1 (dependency-only) test: it calls
  `AppConfig`'s `@Bean` methods directly — no Spring container involved,
  they're just methods — to get real `JdbcTemplate`/`Jedis`/`S3Client`
  instances, then exercises `WidgetRepository`, `WidgetCache`, and
  `WidgetAssets` against them directly. It proves the data-access layer's
  queries/commands are correct, but never invokes a single HTTP route.
- **`ApiTest`** is the Layer 2 (app running, real HTTP) test: it boots
  the actual app in-process (`@SpringBootTest(webEnvironment =
  RANDOM_PORT)`) and calls its real routes with `TestRestTemplate` — JSON
  bodies for `/widgets`, `text/plain` bodies for `/widgets/{id}/spec` —
  including a cache-hit assertion (two consecutive `GET /widgets` calls
  return byte-for-byte identical JSON, the second one served from Redis)
  and a full spec upload/download round trip through the API. This is the
  layer that proves routing, (de)serialization, and the wiring between
  `WidgetController` and the real dependencies are all correct end to
  end — exactly what `DataAccessTest` alone can't catch, since it never
  goes through the HTTP layer.

Both test classes use `@ContextConfiguration(initializers =
MorarixEnvInitializer.class)` (for `ApiTest`) or a plain JUnit 5
`@BeforeAll` (for `DataAccessTest`) to guarantee `.env.morarix` is loaded
before any client or Spring bean tries to connect — see
`MorarixEnvInitializer`'s javadoc for why an initializer is needed for the
`@SpringBootTest` case specifically.
