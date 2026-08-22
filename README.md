# morarix-examples

Runnable, end-to-end examples of services provisioned by
[morarix](https://github.com/morarixhq/morarix). Each subdirectory is a
complete, independent example — its own `morarix.graph.json`, its own app,
its own tests, its own README with exact run/test instructions.

## Minimal examples (one dependency, one per onboarding path)

| Example | Language | Dependency | Onboarding path |
|---|---|---|---|
| [go-postgres](go-postgres) | Go (`net/http`, stdlib) | Postgres | `morarix init` from scratch — app bootstraps its own schema |
| [node-postgres](node-postgres) | Node.js (`http`, stdlib) | Postgres | `morarix import compose` from an existing `docker-compose.yml` — `seed_files`-driven schema/data |

## Richer examples (Postgres + Redis + S3/LocalStack, one per language)

Each of these extends the same "widgets" domain with a Redis cache-aside
read path and an S3-backed file upload/download, to show fidelity mixing
and a `resource` block (S3 bucket auto-creation) alongside a plain
Postgres dependency:

| Example | Language | Framework |
|---|---|---|
| [java-spring-boot](java-spring-boot) | Java | Spring Boot |
| [dotnet-minimal-api](dotnet-minimal-api) | C# | ASP.NET Core Minimal API |
| [node-typescript](node-typescript) | TypeScript | Express |
| [python-fastapi](python-fastapi) | Python | FastAPI |

## What every example has in common

- `morarix up` provisions the declared dependencies and writes
  `.env.morarix` / `morarix.connections.json`; the app itself always runs
  as a native local process, never inside Morarix's control.
- Each example's non-Morarix-aware bridge code (reading `.env.morarix` into
  the process) uses whatever's idiomatic for that language — `dotenv` /
  `python-dotenv` where the ecosystem has one, a small hand-rolled loader
  where it doesn't (Go, Java, .NET).
- Each example has both a Layer 1 (data-access, hits the real dependency
  directly) and a Layer 2 (HTTP-level, hits the app's actual routes) test
  file — see the [usage guide](https://github.com/morarixhq/morarix-docs/blob/main/docs/usage-guide.md#3-testing-philosophy--the-three-layers)'s
  testing philosophy section for what each layer proves and doesn't.

## License
Apache 2.0 — see [LICENSE](LICENSE).
