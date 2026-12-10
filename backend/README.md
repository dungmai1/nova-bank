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

### Run the whole backend from containers

`Dockerfile` builds any of the five services from the reactor with one definition
(`--build-arg SERVICE=<module>`): Temurin 21 JRE, non-root user, Spring Boot layered jar. The
`apps` compose profile starts the services after Postgres and Kafka report healthy and points them
at each other by service name (`DB_HOST=postgres`, `KAFKA_BOOTSTRAP_SERVERS=kafka:29092`):

```bash
cd backend
docker compose -f infra/compose.yaml --profile apps up -d --build
./scripts/smoke-test.sh
docker compose -f infra/compose.yaml --profile apps down -v
```

This profile also starts Prometheus on :9090, scraping the service names (gateway on
`api-gateway:8090`). The host-run setup (`./scripts/dev.sh`) keeps scraping through
`host.docker.internal`. Override `INTERNAL_TOKEN`, `GATEWAY_TOKEN` and `POSTGRES_PASSWORD` with
environment variables as for the host run.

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
| `MANAGEMENT_PORT` | `8090` | gateway actuator (health, metrics, prometheus) |
| `AUTH_RATE_LIMIT` / `AUTH_RATE_LIMIT_ENABLED` | `10` per minute / `true` | gateway |
| `DEMO_SEED` | `true` | identity, wallet |
| `JWT_PRIVATE_KEY` | unset (identity generates and stores a key; required with `prod`) | identity |

### Production profile

Start a production deployment with `SPRING_PROFILES_ACTIVE=prod`. The guards are keyed on that
literal profile name, so any other spelling runs the development defaults. With that profile each
service refuses to start while `INTERNAL_TOKEN`, `GATEWAY_TOKEN` or `DB_PASSWORD` is blank or still
the development default (`dev-internal-token`, `dev-gateway-token`, `novabank`), and identity refuses
to start without `JWT_PRIVATE_KEY`. Dev and test do not activate the profile, so the defaults above
keep working locally.

### Signing key

Identity signs access tokens with one RSA key. Set `JWT_PRIVATE_KEY` to a PEM PKCS#8 private key and
that key is used: it is never read from or written to `signing_keys`, and `/.well-known/jwks.json`
publishes the public key derived from it (kid = the public key's SHA-256 fingerprint), so the gateway
keeps verifying without any change. Leave it unset and the service generates a key on first start and
stores it in `signing_keys`, as it always did, unless `nova.identity.jwt.generate-if-missing` is
false - which `application-prod.yml` sets - and then the service refuses to start before writing
anything.

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private-key.pem
export JWT_PRIVATE_KEY="$(cat jwt-private-key.pem)"
```

Wallet tuning (`services/wallet-core/src/main/resources/application.yml`):
`high-value-threshold` (50M), `max-transfer-amount` (500M), `fraud-fail-open` (false).

Identity tuning (`services/identity-service/src/main/resources/application.yml`):
`refresh.reuse-grace` (30s), `sessions.max-per-user` (10), `session-purge-interval-ms` (3600000), `jwt.access-ttl` (15m),
`jwt.refresh-ttl` (30d).

## Auth sessions

`POST /api/v1/auth/refresh` rotates: the presented token is revoked and a new pair is issued. Two
clients refreshing the same token at once both get a pair, because a token rotated less than
`nova.identity.refresh.reuse-grace` ago is served with a sibling session instead of being read as
reuse. One rotation buys one sibling, and only while the session it produced still works: a second
replay inside the same window, and a replay whose successor a family revoke already killed, are
reuse. Anything else is reuse too - a token rotated before that window, a logged-out token, a token
whose family was already revoked - and ends every still-active session of the user with
`401 invalid_refresh_token`, so the client logs in again. The revoke is committed even though the
call fails. Expired sessions are deleted by a scheduled purge; revoked sessions stay until they
expire, because reuse detection reads them.

Replicas of identity compare their own clock against session, grace and cap timestamps, so they need
NTP-synchronised clocks: a replica that is ahead reads live sessions as expired, one that is behind
serves a grace sibling past its window.

A user holds at most `nova.identity.sessions.max-per-user` (10, `0` = unlimited) active sessions.
Logging in, or a grace-window sibling, beyond that revokes the oldest session (reason
`SESSION_CAP`) in the same transaction, under a lock on the user row so concurrent logins cannot
overshoot. That device's next refresh is a plain `401 invalid_refresh_token` and does **not** count
as reuse, so one more login never logs the user's other devices out.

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

Every service exposes `/actuator/prometheus` on its own port; the gateway serves its actuator
on the management port **8090** (`MANAGEMENT_PORT`) instead of the public :8080 routing port,
so nothing under `/actuator` is reachable through the gateway's public API. Start Prometheus and
Grafana with:

```bash
cd backend
./scripts/dev.sh --observability
# Grafana http://localhost:3005 (admin/admin), dashboard "Nova Bank — Edge & Services"
```

Grafana is provisioned with request rate, p95 latency, 5xx, 429 rate-limit hits, JVM heap and
Hikari panels. Prometheus scrapes the host services through `host.docker.internal` (gateway on
`:8090`).

The gateway limits `/api/v1/auth/**` to `AUTH_RATE_LIMIT` requests per minute per client address
and returns `429 rate_limited` with `Retry-After`. The bucket is per gateway instance; a Redis
limiter is the next step if the gateway is scaled out.

## Not implemented (deliberately)

Service discovery, mTLS, KMS-backed keys, a BFF cookie session, and statement PDF export. See
`docs/system-architecture.md` for the reasoning and production checklist.
