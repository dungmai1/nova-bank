# Nova Bank Backend

Spring Boot microservices for Nova Bank, built to the transfer sequence in
[`docs/system-architecture.md`](../docs/system-architecture.md).

## Services

| Module | Port | Purpose |
|---|---|---|
| `api-gateway` | 8080 | JWT verification, routing, identity headers, CORS |
| `identity-service` | 8081 | users, auth, RS256 JWTs, JWKS, internal lookups |
| `wallet-core` | 8082 | wallets, transfers, ledger, idempotency, outbox |
| `fraud-service` | 8083 | rule-based fraud decisions |

Infrastructure: PostgreSQL 16 on host port **5434** (databases `identity_db`, `wallet_db`),
Kafka on **9092** with topic `wallet.transfer-completed.v1`.

## Quick start

Prerequisites: JDK 21, Docker, and the Maven wrapper (included — no global Maven needed).

```bash
cd backend
./scripts/dev.sh          # Postgres + Kafka + all four services
```

Then, in the repo root:

```bash
npm install
npm run dev               # http://localhost:3002
```

Demo login: **0901000001 / Nova@123456** (also 0901000002, 0901000003).
The gateway also accepts registration of new users; new wallets are provisioned on first use.

Check everything:

```bash
cd backend
./scripts/smoke-test.sh   # 39 assertions through the gateway
./mvnw test               # unit tests: fraud rules, transfer saga, JWT
```

Stop services (`--infra` stops Postgres/Kafka too; data stays in the named volume):

```bash
./scripts/stop.sh
./scripts/stop.sh --infra
```

Reset demo data:

```bash
docker compose -f infra/compose.yaml down -v
./scripts/dev.sh
```

## Transaction history

`GET /api/v1/transactions` reads the double-entry ledger, so deposits and opening balances appear
next to transfers, each with `balanceAfter`; `totals` and `openingBalance`/`closingBalance` let the
statement reconcile with the wallet total. `GET /api/v1/transactions/{id}` is owner-only.

## Run services manually

```bash
docker compose -f infra/compose.yaml up -d
./mvnw -pl services/identity-service spring-boot:run
./mvnw -pl services/fraud-service    spring-boot:run
./mvnw -pl services/wallet-core      spring-boot:run
./mvnw -pl services/api-gateway      spring-boot:run
```

Build everything:

```bash
./mvnw clean package
```

## Configuration

All defaults work locally; override with environment variables:

| Variable | Default | Used by |
|---|---|---|
| `DB_HOST` / `DB_PORT` | `localhost` / `5434` | identity, wallet |
| `DB_USER` / `DB_PASSWORD` | `novabank` / `novabank` | identity, wallet |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | wallet-core |
| `IDENTITY_URL` | `http://localhost:8081` | wallet-core |
| `FRAUD_URL` | `http://localhost:8083` | wallet-core |
| `IDENTITY_URI` / `WALLET_URI` | `http://localhost:8081` / `:8082` | gateway |
| `IDENTITY_JWKS_URI` | `http://localhost:8081/.well-known/jwks.json` | gateway |
| `INTERNAL_TOKEN` | `dev-internal-token` | identity, fraud, wallet |
| `GATEWAY_TOKEN` | `dev-gateway-token` | gateway, wallet |
| `DEMO_SEED` | `true` | identity, wallet |

Wallet tuning (`services/wallet-core/src/main/resources/application.yml`):
`high-value-threshold` (50M), `max-transfer-amount` (500M), `fraud-fail-open` (false).

## Transfer contract

```http
POST /api/v1/transfers
Authorization: Bearer <access token>
Idempotency-Key: 7a9c0b0e-...
Content-Type: application/json

{"recipientPhone":"0901000002","amount":5000000,"currency":"VND","note":"Lunch"}
```

- `201` on a new transfer, `200` + `Idempotent-Replay: true` on replay.
- `409 idempotency_key_reused` if the same key is sent with a different payload.
- `403 fraud_blocked` (with `reasons`), `422 insufficient_funds` / `recipient_not_found`,
  `503 fraud_unavailable` (retryable after 30s).
- Successful transfers write two ledger entries and a `wallet.transfer-completed.v1` Kafka
  event via the transactional outbox.

## Not implemented (deliberately)

Service discovery, mTLS, rate limiting, KMS-backed keys, and a BFF cookie session. See
`docs/system-architecture.md` for the reasoning and production checklist.
