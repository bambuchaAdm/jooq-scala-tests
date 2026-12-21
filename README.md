# jooq-scala-tests

Compatibility matrix: jOOQ syntax vs Scala versions vs databases.

Trigger: Scala 3.9 disables some syntax jOOQ's Scala API relied on. This repo
verifies which constructs compile and run across Scala versions and databases,
and reports results.

## Status

Skeleton only. Matrix design TBD.

## Build tools

Supported: sbt (cross-build via `crossScalaVersions`).

Need another build tool (Maven, Gradle, Mill, scala-cli, Bazel, ...)?
Open an issue. Include:

- build tool and version
- how you wire jOOQ (plugin, codegen, manual)
- Scala versions you care about

Requests with a working minimal example get picked up first.
