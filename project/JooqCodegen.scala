import sbt._
import sbt.Keys._
import scala.sys.process._

/** jOOQ code generation as plain sbt settings. build.sbt only picks a method and passes data. */
object JooqCodegen {
  val jooqVersion = "3.21.10"

  /** Ivy config holding jooq-codegen + JDBC driver; kept off the compile classpath. */
  val Codegen = config("codegen").hide

  val jooqGen = taskKey[Unit]("Run jOOQ codegen against the running Sakila container; writes generated/<db>/")

  /** Where the generator reads the schema from. */
  sealed trait Source
  final case class Jdbc(driverClass: String, url: String, user: String, password: String,
                        metaClass: String, schema: String) extends Source
  /** SQL script parsed by jooq-meta-extensions' DDLDatabase (no database needed). */
  final case class Ddl(script: File, schema: String = "PUBLIC") extends Source

  /** Generator config XML. `version` selects the XSD namespace (major.minor). */
  def configXml(version: String, generator: String, source: Source, packageName: String,
                outDir: File, maxMembers: Option[Int] = None): String = {
    val xsd = version.split("\\.").take(2).mkString(".")
    val (jdbc, database) = source match {
      case j: Jdbc =>
        (s"""  <jdbc>
            |    <driver>${j.driverClass}</driver>
            |    <url>${j.url.replace("&", "&amp;")}</url>
            |    <user>${j.user}</user>
            |    <password>${j.password}</password>
            |  </jdbc>
            |""".stripMargin,
         s"""<name>${j.metaClass}</name>
            |      <inputSchema>${j.schema}</inputSchema>""".stripMargin)
      case d: Ddl =>
        ("",
         s"""<name>org.jooq.meta.extensions.ddl.DDLDatabase</name>
            |      <properties><property><key>scripts</key><value>${d.script.getAbsolutePath}</value></property></properties>
            |      <inputSchema>${d.schema}</inputSchema>""".stripMargin)
    }
    val generate = maxMembers.fold("")(n =>
      s"<generate><maxMembersPerInitialiser>$n</maxMembersPerInitialiser></generate>")
    s"""<configuration xmlns="http://www.jooq.org/xsd/jooq-codegen-$xsd.0.xsd">
       |$jdbc  <generator>
       |    <name>org.jooq.codegen.$generator</name>
       |    <database>
       |      $database
       |    </database>
       |    <target>
       |      <packageName>$packageName</packageName>
       |      <directory>${outDir.getAbsolutePath}</directory>
       |    </target>
       |    $generate
       |  </generator>
       |</configuration>
       |""".stripMargin
  }

  /** Run GenerationTool in a forked JVM on the `codegen` classpath. */
  def run(report: UpdateReport, xml: File, what: String): Unit = {
    val cp = report.select(configurationFilter(Codegen.name)).map(_.getAbsolutePath)
      .mkString(java.io.File.pathSeparator)
    val code = Process(Seq("java", "-cp", cp, "org.jooq.codegen.GenerationTool", xml.getAbsolutePath)).!
    if (code != 0) sys.error(s"jOOQ codegen failed for $what (exit $code)")
  }

  /** Workaround for jOOQ Scala3Generator bug: `addAll(getTables0)` -> `addAll(getTables0())`. */
  def patchAddAll(dir: File): Unit =
    (dir ** "*.scala").get.foreach { f =>
      val src = IO.read(f)
      val fixed = src.replaceAll("""\.addAll\((\w+)\)""", ".addAll($1())")
      if (fixed != src) IO.write(f, fixed)
    }

  /** Sakila-from-a-container module: `jooqGen` writes committed sources to generated/<db.id>/. */
  def dbSettings(db: Dbs.Db): Seq[Setting[_]] = Seq(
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
      val source = Jdbc(db.driverClass, db.url, db.user, db.password, db.metaClass, db.schema)
      IO.write(xml, configXml(jooqVersion, "Scala3Generator", source, s"sakila.${db.id}", out, db.maxMembers))
      run(update.value, xml, db.id)
      if (db.patchAddAll) patchAddAll(out)
    },
  )

  /** DB-free module: generates `tables` trivial tables from SQL at compile time. jOOQ version and
   *  generator come from REPRO_JOOQ / REPRO_GENERATOR so other combinations can be tried. */
  def ddlSettings(tables: Int): Seq[Setting[_]] = {
    val version = sys.env.getOrElse("REPRO_JOOQ", jooqVersion)
    val generator = sys.env.getOrElse("REPRO_GENERATOR", "Scala3Generator")
    Seq(
      ivyConfigurations += Codegen,
      libraryDependencies ++= Seq(
        "org.jooq" % "jooq" % version,
        "org.jooq" % "jooq-codegen" % version % Codegen,
        "org.jooq" % "jooq-meta-extensions" % version % Codegen,
      ),
      Compile / sourceGenerators += Def.task {
        val outDir = (Compile / sourceManaged).value
        val ddl = target.value / "repro.sql"
        val xml = target.value / "repro-codegen.xml"
        IO.delete(outDir); IO.createDirectory(outDir)
        IO.write(ddl, (1 to tables).map(i => f"CREATE TABLE t$i%03d (id INT NOT NULL PRIMARY KEY, name VARCHAR(50));").mkString("\n"))
        IO.write(xml, configXml(version, generator, Ddl(ddl), "repro", outDir))
        run(update.value, xml, name.value)
        (outDir ** "*.scala").get
      }.taskValue,
    )
  }
}
