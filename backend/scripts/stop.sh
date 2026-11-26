#!/usr/bin/env bash
# Stop the Spring Boot services started by dev.sh. Pass --infra to stop Postgres/Kafka too.
set -euo pipefail
cd "$(dirname "$0")/.."

for pid_file in .run/*.pid; do
  [ -e "$pid_file" ] || continue
  pid="$(cat "$pid_file")"
  if kill -0 "$pid" 2>/dev/null; then
    echo "==> Stopping $(basename "$pid_file" .pid) (pid ${pid})"
    kill "$pid" 2>/dev/null || true
  fi
  rm -f "$pid_file"
done

if [ "${1:-}" = "--infra" ]; then
  echo "==> Stopping infrastructure"
  docker compose -f infra/compose.yaml down
fi
