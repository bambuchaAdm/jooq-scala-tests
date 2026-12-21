# jooq-scala-tests

Compatibility matrix: jOOQ syntax vs Scala versions vs databases.

Trigger: Scala 3.9 disables some syntax jOOQ's Scala API relied on. This repo
verifies which constructs compile and run across Scala versions and databases,
and reports results.

## Status

Skeleton only. Matrix design TBD.

## Build tools

Primary build: sbt (cross-build via `crossScalaVersions`).

Other build tools are tracked as separate work, because jOOQ users hit
Scala-version problems through each of them:

| Tool | Why it matters | Status |
|------|----------------|--------|
| sbt | Default for Scala, best cross-build support | planned |
| Maven (`scala-maven-plugin`, jOOQ codegen plugin) | Most common in jOOQ shops; codegen is Maven-native | [issue](https://github.com/bambuchaAdm/jooq-scala-tests/issues/1) |
| Gradle (`scala` plugin, jOOQ codegen plugin) | Common in Java/Kotlin-first projects | [issue](https://github.com/bambuchaAdm/jooq-scala-tests/issues/1) |
| Mill | Fast cross-version builds | [issue](https://github.com/bambuchaAdm/jooq-scala-tests/issues/1) |
| scala-cli | Single-file repros for bug reports | [issue](https://github.com/bambuchaAdm/jooq-scala-tests/issues/1) |
