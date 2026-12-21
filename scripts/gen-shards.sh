#!/usr/bin/env bash
# Build DB `sakila_shards` (PostgreSQL container): Sakila schema + N weekly shard copies of every table
# (actor_w01 .. actor_w52, in one schema). Produces >500 tables in one schema, which makes jOOQ's
# Scala3Generator emit getTables0()/getTables1() naturally (no maxMembersPerInitialiser override).
# Usage: gen-shards.sh [weeks=52]
set -euo pipefail
cd "$(dirname "$0")/.."
WEEKS="${1:-52}"
PG="podman exec -i jooq-scala-tests_postgres_1 psql -q -v ON_ERROR_STOP=1 -U postgres"
$PG -d postgres -c 'DROP DATABASE IF EXISTS sakila_shards' -c 'CREATE DATABASE sakila_shards'
$PG -d sakila_shards < .cache/sakila/postgres-sakila-db/postgres-sakila-schema.sql >/dev/null
$PG -d sakila_shards <<SQL
DO \$\$
DECLARE t text; w int;
BEGIN
  FOR t IN SELECT table_name FROM information_schema.tables
           WHERE table_schema = 'public' AND table_type = 'BASE TABLE' ORDER BY 1 LOOP
    FOR w IN 1..$WEEKS LOOP
      EXECUTE format('CREATE TABLE %I (LIKE %I INCLUDING ALL)', t || '_w' || lpad(w::text, 2, '0'), t);
    END LOOP;
  END LOOP;
END \$\$;
SQL
$PG -d sakila_shards -Atc "select count(*) || ' tables in public' from information_schema.tables where table_schema='public' and table_type='BASE TABLE'"
