#!/usr/bin/env bash
# Compile all modules per Scala version; logs in .cache/matrix/. Usage: matrix.sh [versions...]
cd "$(dirname "$0")/.."
mkdir -p .cache/matrix
vs=("$@"); [ ${#vs[@]} -eq 0 ] && vs=(3.5.2 3.6.4 3.7.4 3.8.4 3.9.0 3.10.1)
for v in "${vs[@]}"; do
  sbt -batch "++$v" clean compile > ".cache/matrix/$v.log" 2>&1
  echo "$v exit=$? errors=$(rg -c '^\[error\] -- ' ".cache/matrix/$v.log" || true)"
done
