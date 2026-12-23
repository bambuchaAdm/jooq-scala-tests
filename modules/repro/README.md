# Repro: Scala3Generator emits `addAll(getTables0)` without parens (jOOQ 3.21.10)

No database needed. 501 trivial tables are written to an SQL script, jOOQ generates code from it with
`DDLDatabase` + `Scala3Generator` (default settings), then Scala compiles the result.

```sh
sbt repro/compile            # Scala 3.5.2
sbt ++3.10.1 repro/compile   # any Scala 3.x
```

Expected: success. Actual: E100 on every Scala 3 line (latest of each: 3.0.2, 3.1.3, 3.2.2, 3.3.9, 3.4.3,
3.5.2, 3.6.4, 3.7.4, 3.8.4, 3.9.0, 3.10.1; 2 errors each). Scala 2.13.18 + jOOQ 3.19.40 (`ScalaGenerator`,
OSS until 3.19) compiles, with a deprecation warning only:
`REPRO_JOOQ=3.19.40 REPRO_GENERATOR=ScalaGenerator sbt "++2.13.18!" repro/compile`.

```
[error] -- [E100] Syntax Error: .../repro/DefaultSchema.scala:3041:18
[error] 3041 |    result.addAll(getTables0)
[error]      |method getTables0 in class DefaultSchema must be called with () argument
```

Cause: with more than `maxMembersPerInitialiser` (default 500) tables in one schema, the generator emits

```scala
override def getTables: List[Table[?]] = {
  val result = new ArrayList[Table[?]]
  result.addAll(getTables0)      // <- generator output, missing ()
  result.addAll(getTables1)
  result
}
private def getTables0(): List[Table[?]] = Arrays.asList[Table[?]](...)
```

In jOOQ source: `JavaGenerator.java` (Scala branch, `out.println("result.addAll(get%ss%s)", ...)`);
the Kotlin branch right below prints `get%ss%s()`.

Workaround: post-process generated files, `.addAll(x)` -> `.addAll(x())`
(see modules `postgres_chunked_patched` / `postgres_shards_patched`), or keep every kind under
`maxMembersPerInitialiser` by raising it.

Fix: `jooq-scala-addall-parens.patch` (one line in `JavaGenerator.java`, against jOOQ `main` f3d6fa5; `git apply` it in a jOOQ checkout). Verified: jOOQ `main` built with it (Maven 3.10.1), repro regenerated, output compiles on Scala 3.5.2 and 3.10.1.
