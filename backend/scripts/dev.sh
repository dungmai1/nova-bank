#!/usr/bin/env bash
# Start Postgres + Kafka, then all five Spring Boot services in the background.
# Pass --observability to also start Prometheus (:9090) and Grafana (:3005).
set -euo pipefail
cd "$(dirname "$0")/.."

RUN_DIR=".run"
LOG_DIR="${LOG_DIR:-/tmp}"
MANAGEMENT_PORT="${MANAGEMENT_PORT:-8090}"
mkdir -p "$RUN_DIR"

echo "==> Starting infrastructure (Postgres :5434, Kafka :9092)"
if [ "${1:-}" = "--observability" ]; then
  docker compose -f infra/compose.yaml --profile observability up -d
else
  docker compose -f infra/compose.yaml up -d
fi

services=(identity-service fraud-service wallet-core notification-service api-gateway)
for service in "${services[@]}"; do
  log="${LOG_DIR}/nova-${service}.log"
  echo "==> Starting ${service} (log: ${log})"
  nohup ./mvnw -B -Dspring-boot.run.fork=false -pl "services/${service}" spring-boot:run > "$log" 2>&1 &
  echo $! > "${RUN_DIR}/${service}.pid"
done

echo "==> Waiting for health endpoints"
for attempt in $(seq 1 60); do
  ready=0
  for port in 8081 8083 8082 8084 "${MANAGEMENT_PORT}"; do
    if curl -fsS "http://localhost:${port}/actuator/health" >/dev/null 2>&1; then
      ready=$((ready + 1))
    fi
  done
  if [ "$ready" -eq 5 ]; then
    echo
    echo "Gateway:      http://localhost:8080"
    echo "Gateway mgmt: http://localhost:${MANAGEMENT_PORT} (health, metrics)"
    echo "Identity:     http://localhost:8081"
    echo "Wallet:       http://localhost:8082"
    echo "Fraud:        http://localhost:8083"
    echo "Notification: http://localhost:8084"
    echo "Frontend:     http://localhost:3002 (npm run dev in repo root)"
    if [ "${1:-}" = "--observability" ]; then
      echo "Prometheus:   http://localhost:9090"
      echo "Grafana:      http://localhost:3005 (admin/admin)"
    fi
    exit 0
  fi
  sleep 2
done

echo "Services did not become healthy in time. Check ${LOG_DIR}/nova-*.log" >&2
exit 1
