ThisBuild / version := "0.1.0-SNAPSHOT"

ThisBuild / scalaVersion := "2.13.14"

libraryDependencies ++= Seq(
  "org.typelevel" %% "cats-core" % "2.10.0",
  "com.disneystreaming" %% "weaver-cats" % "0.8.4" % Test
)

lazy val root = (project in file("."))
  .settings(
    name := "testing"
  )
