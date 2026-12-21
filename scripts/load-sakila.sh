#!/usr/bin/env bash
# Load Sakila into running containers. Usage: load-sakila.sh [postgres mysql mariadb cockroachdb oracle]
set -uo pipefail
cd "$(dirname "$0")/.."
S=.cache/sakila
P=jooq-scala-tests
LOGDIR=.cache/logs; mkdir -p $LOGDIR
run() { podman exec -i "${P}_$1_1" "${@:2}"; }

load_postgres() {
  d=$S/postgres-sakila-db
  cat $d/postgres-sakila-schema.sql $d/postgres-sakila-insert-data.sql |
    run postgres psql -q -v ON_ERROR_STOP=1 -U postgres -d sakila
}
load_mysql() { # $1 = service
  d=$S/mysql-sakila-db
  cat $d/mysql-sakila-schema.sql $d/mysql-sakila-insert-data.sql |
    run "$1" "$( [ "$1" = mariadb ] && echo mariadb || echo mysql )" -uroot -psakila
}
load_cockroachdb() {
  d=$S/cockroachdb-sakila-db
  run cockroachdb cockroach sql --insecure -e 'CREATE DATABASE IF NOT EXISTS sakila'
  cat $d/cockroachdb-sakila-schema.sql $d/cockroachdb-sakila-insert-data.sql |
    run cockroachdb cockroach sql --insecure -d sakila
}
load_oracle() {
  d=$S/oracle-sakila-db
  # schema.sql has ';' and lone '/' after each statement; sqlplus would run each twice.
  { cat $d/oracle-sakila-drop-objects.sql; echo 'WHENEVER SQLERROR EXIT FAILURE'
    python3 scripts/oracle-fix-slash.py < $d/oracle-sakila-schema.sql
    cat $d/oracle-sakila-insert-data.sql
    echo 'EXIT'; } |
    run oracle sqlplus -s sakila/sakila@//localhost/FREEPDB1
}

targets=("$@"); [ ${#targets[@]} -eq 0 ] && targets=(postgres mysql mariadb cockroachdb oracle)
for t in "${targets[@]}"; do
  echo "== $t"
  case $t in
    mysql|mariadb) load_mysql $t ;;
    *) load_$t ;;
  esac > $LOGDIR/load-$t.log 2>&1 && echo "ok" || { echo "FAIL (see $LOGDIR/load-$t.log)"; tail -5 $LOGDIR/load-$t.log; }
done
