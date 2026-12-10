# Nova Bank Backend

Spring Boot microservices for Nova Bank, built to the transfer sequence in
[`docs/system-architecture.md`](../docs/system-architecture.md).

## Services

| Module | Port | Purpose |
|---|---|---|
| `api-gateway` | 8080 | JWT verification, routing, identity headers, CORS, auth rate limit |
| `identity-service` | 8081 | users, auth, RS256 JWTs, JWKS, internal lookups |
| `wallet-core` | 8082 | wallets, transfers, ledger, idempotency, outbox |
| `fraud-service` | 8083 | rule-based fraud decisions |
| `notification-service` | 8084 | Kafka consumer, per-user notifications, read state |

Infrastructure: PostgreSQL 16 on host port **5434** (databases `identity_db`, `wallet_db`,
`notification_db`), Kafka on **9092** with topic `wallet.transfer-completed.v1` and its
`-dlt` dead-letter topic.

## Quick start

Prerequisites: JDK 21, Docker, and the Maven wrapper (included — no global Maven needed).

```bash
cd backend
./scripts/dev.sh          # Postgres + Kafka + all five services
```

Then, in the repo root:

```bash
npm install
npm run dev               # http://localhost:3002
```

Demo login: **0901000001 / Nova@123456** (also 0901000002, 0901000003).
The gateway also accepts registration of new users; new wallets are provisioned on first use.
If Postgres already has a volume from an older run, create the new database once:

```bash
docker compose -f infra/compose.yaml exec postgres \
  psql -U novabank -d postgres -c 'CREATE DATABASE notification_db OWNER novabank'
```

Check everything:

```bash
cd backend
./scripts/smoke-test.sh   # end-to-end assertions through the gateway, including notifications
./mvnw test               # unit + ArchUnit; Testcontainers transfer tests run when Docker is up
```

The transfer test (`TransferConcurrencyTest`) starts PostgreSQL 16 with Testcontainers and proves
that two concurrent debits cannot overdraw, an idempotency replay does not move money twice, and
the outbox carries the fields the notification consumer needs. It is skipped when Docker is
unavailable.

### Docker for Testcontainers

`TransferConcurrencyTest` is skipped (and `./mvnw test` still passes) when Testcontainers cannot
reach Docker, e.g. with a non-default Docker context. Point it at your socket, then confirm the
test really ran:

```bash
export DOCKER_HOST=unix://$HOME/.kiri/run/docker.sock   # your context's socket
export TESTCONTAINERS_RYUK_DISABLED=true                # only if the Ryuk reaper cannot start
./mvnw test && scripts/check-money-tests-ran.sh         # fails if the money tests were skipped
```

CI runs the same check after `./mvnw -B test`.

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
./mvnw -pl services/wallet-core        spring-boot:run
./mvnw -pl services/notification-service spring-boot:run
./mvnw -pl services/api-gateway        spring-boot:run
```

Build everything:

```bash
./mvnw clean package
```

## Configuration

All defaults work locally; override with environment variables:

| Variable | Default | Used by |
|---|---|---|
| `DB_HOST` / `DB_PORT` | `localhost` / `5434` | identity, wallet, notification |
| `DB_USER` / `DB_PASSWORD` | `novabank` / `novabank` | identity, wallet, notification |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | wallet-core, notification |
| `IDENTITY_URL` | `http://localhost:8081` | wallet-core |
| `FRAUD_URL` | `http://localhost:8083` | wallet-core |
| `IDENTITY_URI` / `WALLET_URI` / `NOTIFICATION_URI` | `:8081` / `:8082` / `:8084` | gateway |
| `IDENTITY_JWKS_URI` | `http://localhost:8081/.well-known/jwks.json` | gateway |
| `INTERNAL_TOKEN` | `dev-internal-token` | identity, fraud, wallet |
| `GATEWAY_TOKEN` | `dev-gateway-token` | gateway, wallet, notification |
| `AUTH_RATE_LIMIT` / `AUTH_RATE_LIMIT_ENABLED` | `10` per minute / `true` | gateway |
| `DEMO_SEED` | `true` | identity, wallet |

### Production profile

Start a production deployment with `SPRING_PROFILES_ACTIVE=prod`. With that profile each service
refuses to start while `INTERNAL_TOKEN`, `GATEWAY_TOKEN` or `DB_PASSWORD` is blank or still the
development default (`dev-internal-token`, `dev-gateway-token`, `novabank`). Dev and test do not
activate the profile, so the defaults above keep working locally.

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

## Notifications

The notification service consumes the transfer event, stores one notification for the sender and
one for the recipient in `notification_db`, and exposes:

| Method | Path | Notes |
|---|---|---|
| GET | `/api/v1/notifications?limit=` | newest first, `unreadCount` included |
| POST | `/api/v1/notifications/{id}/read` | idempotent, owner-checked |
| POST | `/api/v1/notifications/read-all` | marks every unread row |

`processed_events(event_id, consumer_group)` makes the consumer idempotent: the marker and the
notification rows commit in one transaction. Failed records are retried three times, then sent to
`wallet.transfer-completed.v1-dlt`.

## Observability

Every service exposes `/actuator/prometheus`. Start Prometheus and Grafana with:

```bash
cd backend
./scripts/dev.sh --observability
# Grafana http://localhost:3005 (admin/admin), dashboard "Nova Bank — Edge & Services"
```

Grafana is provisioned with request rate, p95 latency, 5xx, 429 rate-limit hits, JVM heap and
Hikari panels. Prometheus scrapes the host services through `host.docker.internal`.

The gateway limits `/api/v1/auth/**` to `AUTH_RATE_LIMIT` requests per minute per client address
and returns `429 rate_limited` with `Retry-After`. The bucket is per gateway instance; a Redis
limiter is the next step if the gateway is scaled out.

## Not implemented (deliberately)

Service discovery, mTLS, KMS-backed keys, a BFF cookie session, and statement PDF export. See
`docs/system-architecture.md` for the reasoning and production checklist.
