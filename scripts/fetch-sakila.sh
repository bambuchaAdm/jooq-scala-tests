#!/usr/bin/env bash
# Fetch pinned jOOQ/sakila into .cache/sakila (gitignored, ~60MB).
set -euo pipefail
SHA="${SAKILA_SHA:-e089a5b1ec9af0df7a9c6a5d47d49fa1736a4e84}"
cd "$(dirname "$0")/.."
if [ -d .cache/sakila/.git ]; then
  git -C .cache/sakila fetch -q origin "$SHA" 2>/dev/null || git -C .cache/sakila fetch -q origin
else
  mkdir -p .cache
  git clone -q https://github.com/jOOQ/sakila.git .cache/sakila
fi
git -C .cache/sakila checkout -q "$SHA"
echo "sakila @ $SHA"
