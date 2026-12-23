import JooqCodegen._

ThisBuild / organization := "dev.bambucha.jooqscala"
ThisBuild / version := "0.1.0-SNAPSHOT"

// Cross-build: add more versions here, then `sbt +compile` (or `sbt ++3.6.4 compile`).
val scalaVersions = Seq("3.5.2", "3.6.4", "3.7.4", "3.8.4", "3.9.0", "3.10.1")
ThisBuild / scalaVersion := scalaVersions.head
ThisBuild / crossScalaVersions := scalaVersions

val dbs = Dbs.all

def dbProject(db: Dbs.Db): Project =
  Project(db.id, file(s"modules/${db.id}")).settings(JooqCodegen.dbSettings(db))

lazy val root = (project in file("."))
  .aggregate((dbs.filter(_.inAggregate).map(d => LocalProject(d.id): ProjectReference) :+ (scalaext: ProjectReference)): _*)
  .settings(publish / skip := true, name := "jooq-scala-tests")

lazy val postgres = dbProject(dbs(0))
lazy val mysql = dbProject(dbs(1))
lazy val mariadb = dbProject(dbs(2))
lazy val cockroachdb = dbProject(dbs(3))
lazy val postgres_chunked = dbProject(dbs(4))
lazy val postgres_chunked_patched = dbProject(dbs(5))
lazy val postgres_shards = dbProject(dbs(6))
lazy val postgres_shards_patched = dbProject(dbs(7))

// jOOQ's own Scala extension (infix DSL, implicit conversions), compiled from released sources.
// Run scripts/fetch-jooq-scala-sources.sh first.
lazy val scalaext = (project in file("modules/scalaext"))
  .settings(
    libraryDependencies += "org.jooq" % "jooq" % jooqVersion,
    Compile / unmanagedSourceDirectories += (ThisBuild / baseDirectory).value / ".cache" / "jooq-scala-src",
  )

// Minimal, DB-free reproduction of the large-schema bug (jOOQ Scala3Generator emits `addAll(getTables0)`
// without parens once a schema has > 500 tables; default maxMembersPerInitialiser = 500).
// `sbt repro/compile` is EXPECTED TO FAIL with E100. Not in the root aggregate. See modules/repro/README.md.
// Other combos: REPRO_JOOQ=3.19.40 REPRO_GENERATOR=ScalaGenerator sbt "++2.13.18!" repro/compile
lazy val repro = (project in file("modules/repro"))
  .settings(JooqCodegen.ddlSettings(tables = 501))
