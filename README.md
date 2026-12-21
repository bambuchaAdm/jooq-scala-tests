# jooq-scala-tests

Compatibility matrix: jOOQ syntax vs Scala versions vs databases.

Trigger: Scala 3.9 disables some syntax jOOQ's Scala API relied on. This repo
verifies which constructs compile and run across Scala versions and databases,
and reports results.

## Status

Skeleton only. Matrix design TBD.

## Build tools

Supported: sbt 1.13, Scala 3.5.2, jOOQ 3.21.10 (`Scala3Generator`; Scala 2 codegen is commercial-only since jOOQ 3.20). Cross-build: edit `scalaVersions` in `build.sbt`, run `sbt +compile`.

Need another build tool (Maven, Gradle, Mill, scala-cli, Bazel, ...)?
Open an issue. Include:

- build tool and version
- how you wire jOOQ (plugin, codegen, manual)
- Scala versions you care about

Requests with a working minimal example get picked up first.

## Test database: Sakila

Schema and data come from [jOOQ/sakila](https://github.com/jOOQ/sakila) (BSD 2-Clause), pinned by SHA in `scripts/fetch-sakila.sh`. Not vendored; fetched into `.cache/` (gitignored).

```sh
scripts/fetch-sakila.sh
podman-compose -f containers/compose.yaml up -d
scripts/load-sakila.sh            # or: scripts/load-sakila.sh postgres oracle
```

| DB | Image | Host port | User / password |
|----|-------|-----------|-----------------|
| PostgreSQL 17 | `postgres:17` | 55432 | postgres / sakila (db `sakila`) |
| MySQL 9 | `mysql:9` | 53306 | root / sakila (schema `sakila`) |
| MariaDB 11 | `mariadb:11` | 53307 | root / sakila (schema `sakila`) |
| CockroachDB 25.2 | `cockroachdb/cockroach` | 56257 | root, insecure (db `sakila`) |
| Oracle Free 23 | `gvenzl/oracle-free:23-slim-faststart` | 51521 | sakila / sakila (`FREEPDB1`) |

Verified: every DB returns 200 actors, 1000 films, 16049 payments.

Not yet: SQL Server, DB2 (amd64-only images, emulation on Apple Silicon), YugabyteDB, SQLite (no container needed), H2 (no upstream script).

## Codegen and compile

One sbt module per database (`postgres`, `mysql`, `mariadb`, `cockroachdb`). Generated sources are committed under `generated/<db>/`, so compiling needs no database.

```sh
sbt jooqGen    # regenerate from running containers (needs scripts/load-sakila.sh first)
sbt compile    # compile generated code for all modules
```

Oracle is not wired: jOOQ's Oracle meta module is commercial-only. CockroachDB uses the Postgres meta module.

## Scala version matrix

`scripts/matrix.sh` compiles every module for each Scala version. Latest stable per minor: 3.5.2, 3.6.4, 3.7.4, 3.8.4, 3.9.0, 3.10.1.
Module `scalaext` compiles jOOQ's own `jooq-scala_3.5` sources (`scripts/fetch-jooq-scala-sources.sh`).

| Scala | generated code (4 DBs) | jooq-scala_3.5 sources |
|-------|------------------------|------------------------|
| 3.5.2 | ok | ok |
| 3.6.4 | ok | ok |
| 3.7.4 | ok | ok |
| 3.8.4 | ok | ok |
| 3.9.0 | ok | ok |
| 3.10.1 | ok | ok |

Both only compile library code. Client query code (infix DSL etc.) is not covered yet.

### Known failure: large-schema codegen (E100)

Reproduces the problem from DataSetLinks/jvmRest#1701. Scala3Generator splits a kind (tables, ...) into
`getTables0()`, `getTables1()` ... once it has more than `maxMembersPerInitialiser` (default 500) members,
and emits the calls without parens: `result.addAll(getTables0)`. Compiler: `[E100] method getTables0 in class Public must be called with () argument`.

Sakila is below 500, so module `postgres_chunked` sets `maxMembersPerInitialiser=5` to hit the same path.

| Scala | `postgres_chunked` (raw) | `postgres_chunked_patched` (`.addAll(x)` -> `.addAll(x())`) |
|-------|--------------------------|--------------------------------------------------------------|
| 3.5.2 - 3.10.1 (all six) | E100, 7 errors | ok |

The raw module is excluded from the root aggregate so `sbt compile` stays green; run `sbt postgres_chunked/compile` to see it.

**Minimal DB-free repro:** `sbt repro/compile` (501 tables via `DDLDatabase`, default generator settings) fails with E100. Details: `modules/repro/README.md`.

**Realistic repro:** `scripts/gen-shards.sh` builds `sakila_shards` (Sakila + 52 weekly copies of each table, 1113 tables); then `sbt postgres_shards/jooqGen postgres_shards/compile`. Generated output is gitignored (~15 MB).
