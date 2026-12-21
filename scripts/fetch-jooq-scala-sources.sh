#!/usr/bin/env bash
# Fetch jOOQ's own Scala extension sources (org.jooq:jooq-scala_3.5) into .cache/jooq-scala-src
set -euo pipefail
V="${JOOQ_VERSION:-3.21.10}"
cd "$(dirname "$0")/.."
rm -rf .cache/jooq-scala-src && mkdir -p .cache/jooq-scala-src
curl -fsSL -o .cache/jooq-scala-sources.jar \
  "https://repo1.maven.org/maven2/org/jooq/jooq-scala_3.5/$V/jooq-scala_3.5-$V-sources.jar"
unzip -q .cache/jooq-scala-sources.jar -d .cache/jooq-scala-src
find .cache/jooq-scala-src -name '*.scala' | wc -l
