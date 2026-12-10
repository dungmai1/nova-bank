#!/usr/bin/env bash
# End-to-end smoke test through the API Gateway.
# Requires: backend services running (scripts/dev.sh), curl, jq.
set -euo pipefail

GATEWAY="${GATEWAY:-http://localhost:8080}"
GATEWAY_MANAGEMENT="${GATEWAY_MANAGEMENT:-http://localhost:8090}"
WALLET="${WALLET_URL:-http://localhost:8082}"
INTERNAL_TOKEN="${INTERNAL_TOKEN:-dev-internal-token}"
SUFFIX="$(date +%s)"
SENDER_PHONE="0901$(printf '%06d' $((RANDOM % 1000000)))"
RECIPIENT_PHONE="0902$(printf '%06d' $((RANDOM % 1000000)))"
PASSWORD="Nova@123456"
BODY_FILE="/tmp/nova-smoke-body.json"
HTTP_CODE=""
BODY=""

pass=0
fail=0
check() {
  local label="$1" expected="$2" actual="$3"
  if [ "$expected" = "$actual" ]; then
    echo "  PASS  ${label} (${actual})"
    pass=$((pass + 1))
  else
    echo "  FAIL  ${label}: expected ${expected}, got ${actual}" >&2
    fail=$((fail + 1))
  fi
}

post_json() {
  local url="$1" body="$2" idem="${3:-}" token="${4:-}"
  local args=(-s -o "$BODY_FILE" -w '%{http_code}' -X POST "$url"
    -H 'Content-Type: application/json' -d "$body")
  if [ -n "$idem" ]; then
    args+=(-H "Idempotency-Key: ${idem}")
  fi
  if [ -n "$token" ]; then
    args+=(-H "Authorization: Bearer ${token}")
  fi
  HTTP_CODE="$(curl "${args[@]}")"
  BODY="$(cat "$BODY_FILE")"
}

json() { printf '%s' "$BODY" | jq -r "$1"; }

login() {
  local phone="$1"
  post_json "${GATEWAY}/api/v1/auth/login" \
    "$(jq -n --arg id "$phone" --arg pw "$PASSWORD" '{identifier:$id,password:$pw}')"
  json '.accessToken'
}

echo "==> Health"
check "identity" 200 "$(curl -s -o /dev/null -w '%{http_code}' http://localhost:8081/actuator/health)"
check "fraud" 200 "$(curl -s -o /dev/null -w '%{http_code}' http://localhost:8083/actuator/health)"
check "wallet" 200 "$(curl -s -o /dev/null -w '%{http_code}' http://localhost:8082/actuator/health)"
check "notification" 200 "$(curl -s -o /dev/null -w '%{http_code}' http://localhost:8084/actuator/health)"
check "gateway" 200 "$(curl -s -o /dev/null -w '%{http_code}' "${GATEWAY_MANAGEMENT}/actuator/health")"
check "identity metrics" 200 "$(curl -s -o /dev/null -w '%{http_code}' http://localhost:8081/actuator/prometheus)"
check "wallet metrics" 200 "$(curl -s -o /dev/null -w '%{http_code}' http://localhost:8082/actuator/prometheus)"

echo "==> Register sender ${SENDER_PHONE} and recipient ${RECIPIENT_PHONE}"
post_json "${GATEWAY}/api/v1/auth/register" "$(jq -n \
  --arg phone "$SENDER_PHONE" --arg email "sender-${SUFFIX}@example.com" \
  --arg name "Smoke Sender" --arg password "$PASSWORD" \
  '{phone:$phone,email:$email,fullName:$name,password:$password}')"
check "register sender" 201 "$HTTP_CODE"
post_json "${GATEWAY}/api/v1/auth/register" "$(jq -n \
  --arg phone "$RECIPIENT_PHONE" --arg email "recipient-${SUFFIX}@example.com" \
  --arg name "Smoke Recipient" --arg password "$PASSWORD" \
  '{phone:$phone,email:$email,fullName:$name,password:$password}')"
check "register recipient" 201 "$HTTP_CODE"

SENDER_TOKEN="$(login "$SENDER_PHONE")"
RECIPIENT_TOKEN="$(login "$RECIPIENT_PHONE")"
if [ -z "$SENDER_TOKEN" ] || [ "$SENDER_TOKEN" = "null" ]; then
  echo "Login failed for ${SENDER_PHONE}" >&2
  exit 1
fi

echo "==> Fund sender with 100,000,000 VND (internal API)"
SENDER_ID="$(curl -s "${GATEWAY}/api/v1/users/me" -H "Authorization: Bearer ${SENDER_TOKEN}" | jq -r '.id')"
HTTP_CODE="$(curl -s -o "$BODY_FILE" -w '%{http_code}' -X POST \
  "${WALLET}/internal/v1/wallets/${SENDER_ID}/credit" \
  -H "X-Internal-Token: ${INTERNAL_TOKEN}" -H 'Content-Type: application/json' \
  -d '{"amount":100000000,"note":"Smoke test funding"}')"
BODY="$(cat "$BODY_FILE")"
check "credit" 201 "$HTTP_CODE"

echo "==> Transfer 1,000,000 VND"
KEY="smoke-${SUFFIX}-1"
post_json "${GATEWAY}/api/v1/transfers" "$(jq -n \
  --arg phone "$RECIPIENT_PHONE" --arg note "Smoke" \
  '{recipientPhone:$phone,amount:1000000,note:$note}')" "$KEY" "$SENDER_TOKEN"
check "transfer accepted" 201 "$HTTP_CODE"
TRANSFER_ID="$(json '.id')"
check "not flagged" false "$(json '.flagged')"
check "status" COMPLETED "$(json '.status')"

echo "==> Transaction history reads the ledger"
TX_LIST="$(curl -s "${GATEWAY}/api/v1/transactions?limit=5" -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "deposit is visible" "DEPOSIT" "$(printf '%s' "$TX_LIST" | jq -r '[.items[] | select(.type=="DEPOSIT")][0].type')"
check "deposit amount" "true" "$(printf '%s' "$TX_LIST" | jq -r '[.items[] | select(.type=="DEPOSIT")][0].amount == 100000000')"
check "id is a string" "string" "$(printf '%s' "$TX_LIST" | jq -r '.items[0].id | type')"
check "balance after is present" "true" "$(printf '%s' "$TX_LIST" | jq -r '.items[0].balanceAfter != null')"

TX_ALL="$(curl -s "${GATEWAY}/api/v1/transactions?limit=100" -H "Authorization: Bearer ${SENDER_TOKEN}")"
WALLET_TOTAL="$(curl -s "${GATEWAY}/api/v1/wallets" -H "Authorization: Bearer ${SENDER_TOKEN}" | jq -r '.totalBalance')"
check "closing reconciles with wallet total" "${WALLET_TOTAL}" "$(printf '%s' "$TX_ALL" | jq -r '.closingBalance')"
check "opening is zero without from" "0" "$(printf '%s' "$TX_ALL" | jq -r '.openingBalance | tonumber')"

TX_P1="$(curl -s "${GATEWAY}/api/v1/transactions?limit=1" -H "Authorization: Bearer ${SENDER_TOKEN}")"
CURSOR="$(printf '%s' "$TX_P1" | jq -r '.nextCursor')"
TX_P2="$(curl -s "${GATEWAY}/api/v1/transactions?limit=1&cursor=${CURSOR}" -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "page 2 does not repeat page 1" "true" "$(jq -n \
  --arg a "$(printf '%s' "$TX_P1" | jq -r '.items[0].id')" \
  --arg b "$(printf '%s' "$TX_P2" | jq -r '.items[0].id')" '$a != $b')"
check "invalid limit" 400 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${GATEWAY}/api/v1/transactions?limit=0" -H "Authorization: Bearer ${SENDER_TOKEN}")"

DEPOSIT_ID="$(printf '%s' "$TX_ALL" | jq -r '[.items[] | select(.type=="DEPOSIT")][0].id')"
check "deposit detail" 200 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${GATEWAY}/api/v1/transactions/${DEPOSIT_ID}" -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "other user cannot read the entry" 404 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${GATEWAY}/api/v1/transactions/${DEPOSIT_ID}" -H "Authorization: Bearer ${RECIPIENT_TOKEN}")"
check "unknown entry" 404 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${GATEWAY}/api/v1/transactions/99999999" -H "Authorization: Bearer ${SENDER_TOKEN}")"

SPENDING_INCOME="$(curl -s "${GATEWAY}/api/v1/dashboard/spending?range=7d" \
  -H "Authorization: Bearer ${SENDER_TOKEN}" | jq '[.points[].income] | add')"
check "spending counts the deposit as income" "true" \
  "$(jq -n --argjson v "${SPENDING_INCOME}" '$v >= 100000000')"

BALANCE_AFTER_FIRST="$(curl -s "${GATEWAY}/api/v1/wallets" -H "Authorization: Bearer ${SENDER_TOKEN}" | jq -r '.totalBalance')"

check "receipt has transaction id" "true" "$(json '.transactionId != null')"
check "receipt transaction id is a string" "string" "$(json '.transactionId | type')"

echo "==> Idempotent replay of ${KEY}"
post_json "${GATEWAY}/api/v1/transfers" "$(jq -n \
  --arg phone "$RECIPIENT_PHONE" --arg note "Smoke" \
  '{recipientPhone:$phone,amount:1000000,note:$note}')" "$KEY" "$SENDER_TOKEN"
check "replay" 200 "$HTTP_CODE"
check "same transfer" "$TRANSFER_ID" "$(json '.id')"
BALANCE_AFTER_REPLAY="$(curl -s "${GATEWAY}/api/v1/wallets" -H "Authorization: Bearer ${SENDER_TOKEN}" | jq -r '.totalBalance')"
check "no double debit" "$BALANCE_AFTER_FIRST" "$BALANCE_AFTER_REPLAY"

echo "==> Idempotency-Key reuse with a different payload"
post_json "${GATEWAY}/api/v1/transfers" "$(jq -n \
  --arg phone "$RECIPIENT_PHONE" \
  '{recipientPhone:$phone,amount:2000000}')" "$KEY" "$SENDER_TOKEN"
check "conflict" 409 "$HTTP_CODE"
check "conflict code" idempotency_key_reused "$(json '.properties.code')"

echo "==> Fraud block above the hard limit"
post_json "${GATEWAY}/api/v1/transfers" "$(jq -n \
  --arg phone "$RECIPIENT_PHONE" \
  '{recipientPhone:$phone,amount:250000000}')" "smoke-${SUFFIX}-block" "$SENDER_TOKEN"
check "fraud block" 403 "$HTTP_CODE"
check "block code" fraud_blocked "$(json '.properties.code')"

echo "==> Fraud flag above the review threshold"
post_json "${GATEWAY}/api/v1/transfers" "$(jq -n \
  --arg phone "$RECIPIENT_PHONE" \
  '{recipientPhone:$phone,amount:60000000}')" "smoke-${SUFFIX}-flag" "$SENDER_TOKEN"
check "fraud flag" 201 "$HTTP_CODE"
check "flagged" true "$(json '.flagged')"

echo "==> Dashboard, history, recipient view"
check "wallets" 200 "$(curl -s -o /dev/null -w '%{http_code}' "${GATEWAY}/api/v1/wallets" \
  -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "history" 200 "$(curl -s -o /dev/null -w '%{http_code}' "${GATEWAY}/api/v1/transfers?limit=5" \
  -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "spending" 200 "$(curl -s -o /dev/null -w '%{http_code}' "${GATEWAY}/api/v1/dashboard/spending?range=7d" \
  -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "recipient sees incoming" 200 "$(curl -s -o /dev/null -w '%{http_code}' "${GATEWAY}/api/v1/transfers?limit=1" \
  -H "Authorization: Bearer ${RECIPIENT_TOKEN}")"

echo "==> Notifications (Kafka consumer)"
NOTIFICATIONS=""
for attempt in $(seq 1 20); do
  NOTIFICATIONS="$(curl -s "${GATEWAY}/api/v1/notifications?limit=20" -H "Authorization: Bearer ${RECIPIENT_TOKEN}")"
  if [ "$(printf '%s' "$NOTIFICATIONS" | jq -r '.count >= 2')" = "true" ]; then
    break
  fi
  sleep 0.5
done
check "recipient notifications" "true" "$(printf '%s' "$NOTIFICATIONS" | jq -r '.count >= 2')"
check "incoming notification" "INCOMING" "$(printf '%s' "$NOTIFICATIONS" | jq -r '.items[0].direction')"
check "notification amount" "true" "$(printf '%s' "$NOTIFICATIONS" | jq -r '[.items[].amount] | index(1000000) != null')"
check "unread count" "true" "$(printf '%s' "$NOTIFICATIONS" | jq -r '.unreadCount >= 1')"
check "mark all read" 204 "$(curl -s -o /dev/null -w '%{http_code}' -X POST \
  "${GATEWAY}/api/v1/notifications/read-all" -H "Authorization: Bearer ${RECIPIENT_TOKEN}")"
check "unread cleared" 0 "$(curl -s "${GATEWAY}/api/v1/notifications" \
  -H "Authorization: Bearer ${RECIPIENT_TOKEN}" | jq -r '.unreadCount')"

 echo "==> Security boundaries"
check "gateway blocks /internal" 403 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${GATEWAY}/internal/v1/users/by-phone/${RECIPIENT_PHONE}" -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "wallet rejects direct call" 401 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${WALLET}/api/v1/wallets" -H "X-User-Id: ${SENDER_ID}")"
check "notification rejects direct call" 401 "$(curl -s -o /dev/null -w '%{http_code}' \
  http://localhost:8084/api/v1/notifications -H "X-User-Id: ${SENDER_ID}")"
check "no token" 401 "$(curl -s -o /dev/null -w '%{http_code}' "${GATEWAY}/api/v1/wallets")"

echo
echo "Result: ${pass} passed, ${fail} failed"
[ "$fail" -eq 0 ]
