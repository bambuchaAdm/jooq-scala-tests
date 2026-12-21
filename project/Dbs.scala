import sbt._

object Dbs {
  val jooqVersion = "3.21.10"

  case class Db(
    id: String,
    driverDep: ModuleID,
    driverClass: String,
    url: String,
    user: String,
    password: String,
    metaClass: String,
    schema: String,
)

val all = Seq(
  Db("postgres", "org.postgresql" % "postgresql" % "42.7.15", "org.postgresql.Driver",
    "jdbc:postgresql://localhost:55432/sakila", "postgres", "sakila",
    "org.jooq.meta.postgres.PostgresDatabase", "public"),
  Db("mysql", "com.mysql" % "mysql-connector-j" % "9.5.0", "com.mysql.cj.jdbc.Driver",
    "jdbc:mysql://localhost:53306/sakila", "root", "sakila",
    "org.jooq.meta.mysql.MySQLDatabase", "sakila"),
  Db("mariadb", "org.mariadb.jdbc" % "mariadb-java-client" % "3.5.11", "org.mariadb.jdbc.Driver",
    "jdbc:mariadb://localhost:53307/sakila", "root", "sakila",
    "org.jooq.meta.mariadb.MariaDBDatabase", "sakila"),
  // CockroachDB speaks the Postgres protocol; OSS jOOQ has no dedicated meta class.
  Db("cockroachdb", "org.postgresql" % "postgresql" % "42.7.15", "org.postgresql.Driver",
    "jdbc:postgresql://localhost:56257/sakila?sslmode=disable", "root", "",
    "org.jooq.meta.postgres.PostgresDatabase", "public"),
)

def codegenXml(db: Db, targetDir: File): String =
  s"""<configuration xmlns="http://www.jooq.org/xsd/jooq-codegen-3.21.0.xsd">
     |  <jdbc>
     |    <driver>${db.driverClass}</driver>
     |    <url>${db.url.replace("&", "&amp;")}</url>
     |    <user>${db.user}</user>
     |    <password>${db.password}</password>
     |  </jdbc>
     |  <generator>
     |    <name>org.jooq.codegen.Scala3Generator</name>
     |    <database>
     |      <name>${db.metaClass}</name>
     |      <inputSchema>${db.schema}</inputSchema>
     |    </database>
     |    <target>
     |      <packageName>sakila.${db.id}</packageName>
     |      <directory>${targetDir.getAbsolutePath}</directory>
     |    </target>
     |  </generator>
     |</configuration>
     |""".stripMargin

}
