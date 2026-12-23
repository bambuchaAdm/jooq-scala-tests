**Title:** Scala3Generator emits `result.addAll(getTables0)` without parentheses when a schema has more than `maxMembersPerInitialiser` tables

### Expected behavior

Generated code compiles for schemas of any size.

### Actual behavior

Once a schema has more than `maxMembersPerInitialiser` (default 500) tables, `Scala3Generator` splits `getTables` into chunked helper methods and calls them without parentheses:

```scala
override def getTables: List[Table[?]] = {
  val result = new ArrayList[Table[?]]
  result.addAll(getTables0)      // <- missing ()
  result.addAll(getTables1)      // <- missing ()
  result
}

private def getTables0(): List[Table[?]] = Arrays.asList[Table[?]](
  ...
```

`getTables0` is a Scala-defined method with an empty parameter list, so Scala 3 rejects the bare call:

```
[error] -- [E100] Syntax Error: .../DefaultSchema.scala:3041:18
[error] 3041 |    result.addAll(getTables0)
[error]      |                  ^^^^^^^^^^
[error]      |method getTables0 in class DefaultSchema must be called with () argument
```

It fails the same way on the latest release of every Scala 3 line (3.0.2, 3.1.3, 3.2.2, 3.3.9, 3.4.3, 3.5.2, 3.6.4, 3.7.4, 3.8.4, 3.9.0, 3.10.1), with exactly 2 E100 errors each. So it is a generator bug, not a Scala version regression.

On Scala 2.13.18 (jOOQ 3.19.40, the last release with the OSS `ScalaGenerator`) the same generated call only produces a deprecation warning (auto-application, since 2.13.3), so the bug has been latent there and is a hard error in Scala 3.

Real-world trigger: a schema with ~1000 tables (e.g. one table per weekly shard).

### Steps to reproduce the problem

No database needed. Reproduction: https://github.com/bambuchaAdm/jooq-scala-tests/tree/main/modules/repro

```sh
git clone https://github.com/bambuchaAdm/jooq-scala-tests
cd jooq-scala-tests
sbt repro/compile
```

The build writes 501 trivial tables (`CREATE TABLE t001 (id INT NOT NULL PRIMARY KEY, name VARCHAR(50));` ...) to an SQL script, runs `Scala3Generator` with `DDLDatabase` and default settings, and compiles the output.

### Cause

`JavaGenerator`, Scala branch, `out.println("result.addAll(get%ss%s)", type.getSimpleName(), i / maxMembersPerInitialiser());`
The Kotlin branch directly below prints `get%ss%s()`.

Suggested fix (one line, no line numbers shifted; applies cleanly to `main` at f3d6fa5):

```diff
--- a/jOOQ-codegen/src/main/java/org/jooq/codegen/JavaGenerator.java
+++ b/jOOQ-codegen/src/main/java/org/jooq/codegen/JavaGenerator.java
@@ -10733,7 +10733,7 @@ public class JavaGenerator extends AbstractGenerator {
                     for (int i = 0; i < definitions.size(); i += maxMembersPerInitialiser())
-                        out.println("result.addAll(get%ss%s)", type.getSimpleName(), i / maxMembersPerInitialiser());
+                        out.println("result.addAll(get%ss%s())", type.getSimpleName(), i / maxMembersPerInitialiser());
```

I built jOOQ `main` (f3d6fa5) with this patch (Maven 3.10.1, JDK 27), regenerated the 501-table repro with it, and the output has `result.addAll(getTables0())`. That output compiles on Scala 3.5.2 and 3.10.1. I read CONTRIBUTING.md and am not sending a PR; this is the change I'd suggest.

Workarounds until fixed: raise `<generate><maxMembersPerInitialiser>` above the largest definition count, or post-process generated sources with `.addAll(x)` to `.addAll(x())`.

### Versions

- jOOQ: 3.21.10 (OSS); the code is unchanged on `main` as of 2026-12-18 (f3d6fa5)
- Database: none (`DDLDatabase`); also seen with PostgreSQL 17
- OS: macOS (arm64)
- Java: 27
- Scala: 3.0.2 to 3.10.1 (latest of each 3.x line); 2.13.18 with jOOQ 3.19.40 compiles with a deprecation warning

(Only tables were tested. The same code path is used for other definition kinds via `type.getSimpleName()`; I did not verify those.)
