# Repro: Scala3Generator emits `addAll(getTables0)` without parens (jOOQ 3.21.10)

No database needed. 501 trivial tables are written to an SQL script, jOOQ generates code from it with
`DDLDatabase` + `Scala3Generator` (default settings), then Scala compiles the result.

```sh
sbt repro/compile            # Scala 3.5.2
sbt ++3.10.1 repro/compile   # any Scala 3.x
```

Expected: success. Actual (all Scala versions 3.5.2 - 3.10.1):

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
