import scala.sys.process._

ThisBuild / organization := "dev.bambucha.jooqscala"
ThisBuild / version := "0.1.0-SNAPSHOT"

// Cross-build: add more versions here, then `sbt +compile` (or `sbt ++3.6.4 compile`).
val scalaVersions = Seq("3.5.2", "3.6.4", "3.7.4", "3.8.4", "3.9.0", "3.10.1")
ThisBuild / scalaVersion := scalaVersions.head
ThisBuild / crossScalaVersions := scalaVersions

val jooqVersion = Dbs.jooqVersion

val Codegen = config("codegen").hide

val jooqGen = taskKey[Unit]("Run jOOQ Scala3Generator against the running Sakila container; writes generated/<db>/")

val dbs = Dbs.all

def dbProject(db: Dbs.Db): Project =
  Project(db.id, file(s"modules/${db.id}"))
    .settings(
      ivyConfigurations += Codegen,
      libraryDependencies ++= Seq(
        "org.jooq" % "jooq" % jooqVersion,
        "org.jooq" % "jooq-codegen" % jooqVersion % Codegen,
        db.driverDep % Codegen,
      ),
      // Generated sources are committed so the Scala-version matrix compiles without a DB.
      Compile / unmanagedSourceDirectories += (ThisBuild / baseDirectory).value / "generated" / db.id,
      jooqGen := {
        val out = (ThisBuild / baseDirectory).value / "generated" / db.id
        IO.delete(out)
        IO.createDirectory(out)
        val xml = target.value / "jooq-codegen.xml"
        IO.write(xml, Dbs.codegenXml(db, out))
        val cp = update.value.select(configurationFilter(Codegen.name)).map(_.getAbsolutePath).mkString(java.io.File.pathSeparator)
        val cmd = Seq("java", "-cp", cp, "org.jooq.codegen.GenerationTool", xml.getAbsolutePath)
        val code = Process(cmd).!
        if (code != 0) sys.error(s"jOOQ codegen failed for ${db.id} (exit $code)")
        if (db.patchAddAll)
          (out ** "*.scala").get.foreach { f =>
            val src = IO.read(f)
            val fixed = src.replaceAll("""\.addAll\((\w+)\)""", ".addAll($1())")
            if (fixed != src) IO.write(f, fixed)
          }
      },
    )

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
// without parens once a schema has > 500 tables). `sbt repro/compile` is EXPECTED TO FAIL with E100.
// Not in the root aggregate. See modules/repro/README.md.
lazy val repro = (project in file("modules/repro"))
  .settings(
    ivyConfigurations += Codegen,
    // Override to test other combos, e.g. REPRO_JOOQ=3.19.40 REPRO_GENERATOR=ScalaGenerator sbt ++2.13.18! repro/compile
    libraryDependencies ++= {
      val v = sys.env.getOrElse("REPRO_JOOQ", jooqVersion)
      Seq(
        "org.jooq" % "jooq" % v,
        "org.jooq" % "jooq-codegen" % v % Codegen,
        "org.jooq" % "jooq-meta-extensions" % v % Codegen,
      )
    },
    Compile / sourceGenerators += Def.task {
      val tables = 501 // jOOQ default maxMembersPerInitialiser = 500
      val outDir = (Compile / sourceManaged).value
      val ddl = target.value / "repro.sql"
      val xml = target.value / "repro-codegen.xml"
      IO.delete(outDir); IO.createDirectory(outDir)
      IO.write(ddl, (1 to tables).map(i => f"CREATE TABLE t$i%03d (id INT NOT NULL PRIMARY KEY, name VARCHAR(50));").mkString("\n"))
      IO.write(xml,
        s"""<configuration xmlns="http://www.jooq.org/xsd/jooq-codegen-${sys.env.getOrElse("REPRO_JOOQ", jooqVersion).split("\\.").take(2).mkString(".")}.0.xsd">
           |  <generator>
           |    <name>org.jooq.codegen.${sys.env.getOrElse("REPRO_GENERATOR", "Scala3Generator")}</name>
           |    <database>
           |      <name>org.jooq.meta.extensions.ddl.DDLDatabase</name>
           |      <properties><property><key>scripts</key><value>${ddl.getAbsolutePath}</value></property></properties>
           |      <inputSchema>PUBLIC</inputSchema>
           |    </database>
           |    <target><packageName>repro</packageName><directory>${outDir.getAbsolutePath}</directory></target>
           |  </generator>
           |</configuration>
           |""".stripMargin)
      val cp = update.value.select(configurationFilter(Codegen.name)).map(_.getAbsolutePath).mkString(java.io.File.pathSeparator)
      val code = Process(Seq("java", "-cp", cp, "org.jooq.codegen.GenerationTool", xml.getAbsolutePath)).!
      if (code != 0) sys.error(s"codegen failed (exit $code)")
      (outDir ** "*.scala").get
    }.taskValue,
  )
