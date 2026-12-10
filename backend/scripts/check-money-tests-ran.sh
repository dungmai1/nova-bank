#!/usr/bin/env bash
# Fails when the money-safety tests did not actually execute.
# TransferConcurrencyTest is @Testcontainers(disabledWithoutDocker = true): without a reachable
# Docker it is reported as SKIPPED and `mvn test` still passes. Run this after `./mvnw test`.
set -euo pipefail
cd "$(dirname "$0")/.."

report="services/wallet-core/target/surefire-reports/TEST-com.novabank.wallet.service.TransferConcurrencyTest.xml"
if [ ! -f "$report" ]; then
  echo "FAIL: $report not found - TransferConcurrencyTest did not run" >&2
  exit 1
fi

header="$(grep -m1 '<testsuite ' "$report")"
attr() { printf '%s' "$header" | sed -n "s/.* $1=\"\([0-9]*\)\".*/\1/p"; }
tests="$(attr tests)"; skipped="$(attr skipped)"; failures="$(attr failures)"; errors="$(attr errors)"

if [ -z "$tests" ] || [ "$tests" -eq 0 ] || [ "${skipped:-0}" -gt 0 ] || [ "${failures:-0}" -gt 0 ] || [ "${errors:-0}" -gt 0 ]; then
  echo "FAIL: TransferConcurrencyTest tests=${tests:-?} skipped=${skipped:-?} failures=${failures:-?} errors=${errors:-?}" >&2
  echo "      Docker must be reachable (see backend/README.md, 'Docker for Testcontainers')." >&2
  exit 1
fi
echo "OK: TransferConcurrencyTest ran ${tests} tests, none skipped"
