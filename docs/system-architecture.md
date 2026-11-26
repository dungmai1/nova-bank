# Nova Bank — System Architecture

Backend for the Nova Bank demo: a Spring Boot microservice system behind a single API
Gateway, with Identity, Wallet Core, a Fraud decision service and a Notification consumer,
PostgreSQL per bounded context, and Kafka for post-transfer events.

Stack: **Java 21 · Spring Boot 4.2 · Spring Cloud 2026.0 (Gateway 5.1) · PostgreSQL 16 · Kafka 3.9 (KRaft) · Next.js 16 frontend**

## 1. Context

```mermaid
graph LR
    Client[Next.js client] -->|HTTPS + JWT| GW[API Gateway :8080]
    GW -->|/api/v1/auth, /api/v1/users| ID[Identity Service :8081]
    GW -->|/api/v1/wallets, /transfers, /dashboard| WC[Wallet Core :8082]
    GW -->|/api/v1/notifications| NS[Notification Service :8084]
    WC -->|GET /internal/v1/users/*| ID
    WC -->|POST /internal/v1/evaluations| FR[Fraud Service :8083]
    WC -->|SQL + transactional outbox| WDB[(wallet_db)]
    ID -->|SQL| IDB[(identity_db)]
    WC -->|wallet.transfer-completed.v1| K[(Kafka)]
    K -->|transfer-completed| NS
    NS -->|SQL| NDB[(notification_db)]
```

| Component | Port | Owns data | Responsibility |
|---|---|---|---|
| API Gateway | 8080 | — | Edge routing, JWT verification (JWKS), identity header injection, CORS, auth rate limit, blocks `/internal/**` |
| Identity Service | 8081 | `identity_db` | Users, BCrypt credentials, refresh sessions, RS256 access tokens, JWKS, internal user lookups |
| Wallet Core | 8082 | `wallet_db` | Wallets, transfers, double-entry ledger, idempotency keys, outbox |
| Fraud Service | 8083 | in-memory | Explainable rule evaluation; no database, horizontally scalable |
| Notification Service | 8084 | `notification_db` | Transfer notifications, per-user read state, Kafka consumer + DLT |
| PostgreSQL | 5434 (host) | three databases | One database per bounded context |
| Kafka | 9092 | `wallet.transfer-completed.v1` + `-dlt` | Post-commit domain events and dead letters |

No service-discovery server: routes are explicit (`IDENTITY_URI`, `WALLET_URI`, `NOTIFICATION_URI`).
This keeps the local system small; the same layout maps cleanly to Kubernetes Services or Eureka later.

## 2. Transfer flow (implemented)

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant G as API Gateway
    participant W as Wallet Core
    participant F as Fraud Service
    participant I as Identity Service
    participant DB as wallet_db
    participant K as Kafka
    participant N as Notification Service
    participant NDB as notification_db

    C->>G: POST /api/v1/transfers + Idempotency-Key
    G->>G: Verify RS256 JWT via Identity JWKS
    G->>W: Authenticated request (X-User-Id, gateway token)
    W->>DB: Reserve idempotency key (INSERT … ON CONFLICT DO NOTHING)
    W->>I: GET /internal/v1/users/by-phone/{phone}
    I-->>W: Recipient user identity, status, tier
    W->>F: POST /internal/v1/evaluations
    F-->>W: PASS / FLAG / BLOCK / unavailable
    opt High-value transfer
        W->>I: GET /internal/v1/users/{userId}
        I-->>W: Current active status
    end
    W->>DB: BEGIN; lock both wallets in id order
    W->>DB: Validate balance; debit; credit; two ledger entries; transfer; outbox
    DB-->>W: COMMIT
    W-->>G: 201 SUCCESS
    G-->>C: 201 SUCCESS
    W-)K: Publish wallet.transfer-completed.v1 (outbox worker)
    K-)N: transfer-completed
    N->>NDB: dedupe marker + two notifications (one TX)
```

### Branch behaviour

| Fraud result | HTTP | Money moved | Transfer record | Idempotency key |
|---|---|---|---|---|
| `PASS` | 201 | Yes | `COMPLETED`, `flagged=false` | `COMPLETED` |
| `FLAG` | 201 | Yes | `COMPLETED`, `flagged=true`, decision stored | `COMPLETED` |
| `BLOCK` | 403 `fraud_blocked` | No | not persisted | `FAILED`, not retryable |
| Unavailable (default) | 503 `fraud_unavailable` | No | not persisted | `FAILED`, retryable after 30s |
| Insufficient funds | 422 `insufficient_funds` | No | not persisted | `FAILED`, not retryable |
| Recipient missing/inactive | 422 | No | not persisted | `FAILED`, not retryable |
| Same key + same payload | 200 replay | No | returns original | unchanged |
| Same key + different payload | 409 `idempotency_key_reused` | No | — | unchanged |
| Same key while in flight | 409 `request_in_progress` | No | — | unchanged |

`FLAG` means "allowed, but reviewed"; a stricter product could hold the transfer as
`PENDING_REVIEW` and debit in a second step. `UNAVAILABLE` is fail-closed by default
(`nova.wallet.fraud-fail-open=false`); if enabled, the transfer proceeds flagged.

## 3. Idempotency

`idempotency_keys` is keyed by `(user_id, idem_key)` and reserved before any remote call, so a
crash or client retry cannot move money twice.

```mermaid
stateDiagram-v2
    [*] --> RESERVED: insert on conflict do nothing
    RESERVED --> COMPLETED: commit transfer + ledger + outbox (same TX)
    RESERVED --> FAILED: problem response stored
    FAILED --> RESERVED: retryable && older than 30s
    COMPLETED --> [*]
```

- The request hash covers recipient phone, amount, currency and note. Reusing a key with a
  different payload is rejected.
- Replays return the original transfer (`Idempotent-Replay: true`, HTTP 200) rebuilt from the
  transfer row — no second ledger entry.
- Completion happens in the same transaction as debit/credit, so there is no window where the
  money moved but the key is still `RESERVED`.

## 4. Money integrity

- **Double-entry**: each transfer writes one `DEBIT` and one `CREDIT` in `ledger_entries`
  with `balance_after`, so every wallet balance can be rebuilt and audited.
- **Decimal money**: `NUMERIC(19,2)` + `BigDecimal`; amounts validated to 2 decimals and to a
  per-transfer limit (`nova.wallet.max-transfer-amount`, default 500,000,000).
- **Deadlock-free locking**: both wallets are selected `FOR UPDATE` ordered by wallet id.
- **No overdraft**: balance check happens under the row locks, not before the transaction.
- **Outbox**: the Kafka event is inserted in the transfer transaction; a scheduled worker
  publishes it with `SELECT … FOR UPDATE SKIP LOCKED` and marks it `PUBLISHED`. At-least-once
  delivery; consumers should deduplicate on `eventId` / `transferId`.

## 5. Fraud rules

Stateless and explainable; Wallet Core supplies velocity context so Fraud needs no history DB.

| Rule | Decision | Default |
|---|---|---|
| Recipient on blocklist / not `ACTIVE` | BLOCK | — |
| Amount > hard limit | BLOCK | 200,000,000 VND |
| ≥ 5 transfers in 10 minutes | BLOCK | velocity |
| ≥ 5 distinct recipients in 24h | BLOCK | fan-out |
| Amount > review threshold | FLAG | 50,000,000 VND |
| New recipient and amount > 20,000,000 | FLAG | — |
| Account < 7 days and amount > 10,000,000 | FLAG | — |
| 23:00–05:00 and amount > 30,000,000 | FLAG | Asia/Ho_Chi_Minh |
| Otherwise | PASS | score 5 |

Each response includes `evaluationId`, `decision`, `score` and reason codes; Wallet Core stores
the decision + evaluation id on the transfer.

## 6. Security model

- Identity signs access tokens with **RS256** and publishes the public key at
  `/.well-known/jwks.json`. Keys are persisted in `signing_keys` (dev convenience; use KMS/HSM
  in production).
- The gateway verifies signature, issuer and expiry; it strips client-supplied `X-User-*`,
  `X-Internal-Token` and `X-Gateway-Token` headers, then injects identity derived from the JWT
  (name/phone are URL-encoded UTF-8).
- Wallet Core refuses requests that do not carry the shared gateway token, so it cannot be
  called directly. `/internal/**` requires `X-Internal-Token` on every service.
- The gateway denies `/internal/**` (403); its own actuator exposes only health, info and Prometheus.
- Refresh tokens are opaque, SHA-256 hashed at rest, rotated on every refresh, and revocable.
- Passwords: BCrypt cost 12; registration enforces ≥10 chars with letter + digit.
- The gateway caps `/api/v1/auth/**` at `AUTH_RATE_LIMIT` (default 10) requests per minute per
  client address and answers `429 rate_limited` with `Retry-After`. The bucket is in-memory and
  per instance; scaling the gateway out requires a shared counter (Redis).

Production gaps that are intentionally out of scope here: TLS/mTLS between services, secrets
management, distributed rate limiting/WAF, httpOnly cookie BFF sessions, KMS-backed keys, audit log export.

## 7. Data model (wallet_db)

```
wallets(id, user_id, currency, type, name, balance, status, version, created_at, updated_at)
  unique(user_id, currency, type)
transfers(id, reference, idempotency_key, request_hash, sender_*, recipient_*,
          amount, currency, note, status, flagged, fraud_*, created_at, completed_at)
ledger_entries(id, transfer_id, wallet_id, direction, amount, balance_after, description, created_at)
idempotency_keys(user_id, idem_key, request_hash, state, transfer_id, response_status,
                 failure_code, failure_detail, retryable, created_at, updated_at)
outbox_events(id, aggregate_type, aggregate_id, event_type, payload jsonb, status,
              attempts, created_at, published_at)
```

`identity_db`: `users`, `auth_sessions`, `signing_keys`.

`notification_db`: `notifications` (one row per recipient, with `read_at`) and
`processed_events(event_id, consumer_group)` for idempotent Kafka consumption. The dedupe marker
and the notification rows are written in the same transaction, so an at-least-once redelivery
cannot duplicate a notification.

The customer-facing transaction history is **read from `ledger_entries`**, not from `transfers`:
one ledger row = one history row, with `balance_after`, and a row whose `transfer_id IS NULL`
(deposit, opening balance) is served as `type=DEPOSIT` with counterparty `NOVA BANK`. The UI's
statement therefore reconciles: opening balance + inflows − outflows = current wallet total.

## 8. API surface (through the gateway)

| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | `/api/v1/auth/register` | public | 201 + tokens |
| POST | `/api/v1/auth/login` | public | phone/email + password |
| POST | `/api/v1/auth/refresh` | public | rotates refresh token |
| POST | `/api/v1/auth/logout` | public | revokes refresh token |
| GET | `/api/v1/users/me` | Bearer | profile |
| GET | `/api/v1/wallets` | Bearer | accounts + total balance |
| GET | `/api/v1/wallets/summary` | Bearer | same shape as `/wallets` |
| POST | `/api/v1/transfers` | Bearer + `Idempotency-Key` | transfer; response includes `transactionId` |
| GET | `/api/v1/transfers?limit=` | Bearer | recent history (both directions) |
| GET | `/api/v1/transfers/{id}` | Bearer | owner-only |
| GET | `/api/v1/transactions?limit&cursor&direction&from&to&walletId` | Bearer | ledger-backed history, keyset paginated, `totals` + opening/closing balance |
| GET | `/api/v1/transactions/{id}` | Bearer | one ledger entry, owner-only |
| GET | `/api/v1/dashboard/spending?range=7d\|30d\|3m\|12m` | Bearer | chart buckets, computed from the ledger |
| GET | `/api/v1/notifications?limit=` | Bearer | newest first, unread count, owner-scoped |
| POST | `/api/v1/notifications/{id}/read` | Bearer | idempotent read marker |
| POST | `/api/v1/notifications/read-all` | Bearer | marks all unread rows |

Internal (not routable through the gateway): Identity `GET /internal/v1/users/by-phone/{phone}`,
`GET /internal/v1/users/{id}`; Fraud `POST /internal/v1/evaluations`,
`GET /internal/v1/evaluations/{id}`; Wallet `POST /internal/v1/wallets/{userId}/credit`.

## 9. Frontend integration

- `lib/api.ts` owns the gateway base URL, token storage, error mapping and 401→refresh→retry.
- Login calls `POST /api/v1/auth/login`; the dashboard loads profile, wallets, recent transfers
  and all four spending ranges in parallel.
- Existing UI components now accept data props and keep their original mock data as a fallback,
  so the design renders even when the backend is down.
- `/notifications` reads `GET /api/v1/notifications`; read state is stored in `notification_db`,
  not in `localStorage`, so it follows the user across devices.

## 10. Observability

- Every service exposes Micrometer metrics at `/actuator/prometheus`, tagged with
  `application=<service>`; HTTP histograms are enabled for p95 calculations.
- `docker compose -f infra/compose.yaml --profile observability up -d` starts Prometheus (:9090)
  and Grafana (:3005, admin/admin), provisioned with the dashboard “Nova Bank — Edge &
  Services”: request rate, p95 latency, 5xx, 429 rate-limit hits, JVM heap, Hikari and consumer
  lag.
- Prometheus scrapes the host-run services through `host.docker.internal`. Metrics are not
  routed under `/api/**`; each service's actuator port is reachable only inside the local network
  (the gateway's own actuator exposes health, info and Prometheus for scraping).

## 11. Decisions and next steps

1. **Outbox over dual writes** — at-least-once Kafka events without 2PC.
2. **Fail-closed fraud** — availability of the fraud service cannot silently disable controls.
3. **No Kafka for the transfer path** — synchronous fraud keeps the user-facing flow simple;
   Kafka is used only for downstream consumers.
4. **Static routes** — add Eureka/Consul or Kubernetes DNS if this grows beyond a demo.
5. **Next**: transfer review queue for `FLAG`, statement PDF export, OpenAPI contract tests,
   Redis-backed rate limiting for multiple gateway replicas, and BFF cookies.

The notification consumer, auth rate limiting, Prometheus/Grafana and the Testcontainers
concurrency suite are implemented.
