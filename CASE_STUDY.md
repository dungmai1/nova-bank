# Nova Bank — engineering case study

A small internet-banking demo built to answer one question: **what does it take to move money
without moving it twice?**

The UI is in Vietnamese and intentionally small. The interesting part is the path behind
`POST /api/v1/transfers`: identity, fraud, idempotency, a double-entry ledger, a transactional
outbox, Kafka and a notification consumer.

Live walkthrough (run locally): **`/how-it-works`**. It contains the same story as this file,
plus a screen → API → service → table → test map.

> Scope: a demo, not a bank. It has no real money, card issuing, KYC provider, OTP channel or
> regulatory reporting. Production gaps are listed at the end on purpose.

## At a glance

| | |
|---|---|
| Frontend | Next.js 16, React 19, TypeScript, Tailwind v4, Three.js |
| Backend | Java 21, Spring Boot 4.2, Spring Cloud Gateway 5.1 |
| Data | PostgreSQL 16 — one database per bounded context |
| Events | Kafka 3.9 (KRaft), transactional outbox, dead-letter topic |
| Services | API Gateway `:8080`, Identity `:8081`, Wallet Core `:8082`, Fraud `:8083`, Notification `:8084` |
| Auth | RS256 access tokens, JWKS, rotating opaque refresh tokens, BCrypt cost 12 |
| Tests | JUnit, ArchUnit, Mockito, Testcontainers (PostgreSQL), end-to-end smoke script |

## Invariants

These are the rules the code is built around; everything else is negotiable.

1. A retry with the same idempotency key never moves money twice.
2. Two concurrent debits cannot overdraw a wallet.
3. Every transfer has exactly two ledger entries; their sum is zero.
4. A Kafka redelivery cannot create a second notification.
5. The history shown to the customer reconciles with the wallet balance.
6. The value of an access token is only trusted at the edge.

## Architecture

```
Next.js UI
    │ HTTPS + Bearer JWT
    ▼
API Gateway :8080 ── verifies RS256 via JWKS, injects X-User-Id, rate-limits /auth
    │ internal token
    ├── Identity :8081        users, auth_sessions, signing_keys
    ├── Wallet Core :8082     wallets, transfers, ledger, idempotency, outbox
    │      └── Fraud :8083    stateless rule engine, no database
    └── Notification :8084    notifications, processed_events, Kafka consumer
                                  ▲
Wallet Core ── outbox relay ──► Kafka ──┘
```

Each service owns its database. There is no shared schema and no cross-database read. The Fraud
service receives context from Wallet Core and stays horizontally scalable. Routes are explicit;
there is no service-discovery server because the demo runs as one compose file.

Full sequences and data model: [`docs/system-architecture.md`](docs/system-architecture.md).
Screen-by-screen diagrams: [`docs/feature-diagrams.md`](docs/feature-diagrams.md).

## Transfer, step by step

1. Client sends `POST /api/v1/transfers` with a fresh `Idempotency-Key`.
2. Gateway verifies the JWT, strips client-supplied identity headers, injects `X-User-Id`.
3. Wallet Core reserves `(user_id, idem_key)` with `INSERT … ON CONFLICT DO NOTHING` **before any
   remote call**. The request hash covers recipient phone, amount, currency and note.
4. Identity resolves the recipient by phone through an internal token.
5. Fraud returns `PASS`, `FLAG` or `BLOCK` with reason codes.
6. Wallet Core opens a transaction, locks both wallets in id order, validates the balance, debits
   and credits, writes two ledger entries, the transfer and the outbox event, then commits.
7. The response is `201` with a `transactionId`; a replay returns `200` with the original transfer.
8. The outbox relay publishes `wallet.transfer-completed.v1`; Notification dedupes by `event_id`
   and writes two notifications in the same transaction.

### Failure behaviour

| Situation | HTTP | Money moved | Transfer row | Idempotency key |
|---|---|---|---|---|
| Fraud `PASS` | 201 | Yes | `COMPLETED` | `COMPLETED` |
| Fraud `FLAG` | 201 | Yes, flagged | `COMPLETED` | `COMPLETED` |
| Fraud `BLOCK` | 403 | No | not written | `FAILED`, not retryable |
| Fraud unavailable | 503 | No | not written | `FAILED`, retryable after 30s |
| Insufficient funds | 422 | No | not written | `FAILED`, not retryable |
| Same key, same payload | 200 | No | returns original | unchanged |
| Same key, different payload | 409 | No | — | unchanged |
| Same key, in flight | 409 | No | — | unchanged |

`FLAG` is “allowed but reviewed”. A stricter product would hold it as `PENDING_REVIEW` and debit
in a second step; that trade-off is written down rather than hidden.

## Decisions and trade-offs

| Decision | Why | Cost |
|---|---|---|
| **Transactional outbox** instead of writing DB + Kafka | No 2PC; a crash cannot publish an event for a rolled-back transfer, or lose an event for a committed one | Events are eventually consistent; the relay needs monitoring |
| **Reserve idempotency before remote calls** | A timeout between debit and response must still be safe to retry | An extra table and a cleanup policy |
| **Ledger is the read model** | `balance_after` makes statements reconcile; deposits have a real row | More rows and a mapper; writes are a little heavier |
| **Fraud fail-closed by default** | Availability must not silently disable controls | Fraud latency is on the transfer path; fail-open is an explicit switch |
| **JWT verified once at the gateway** | Services stay simple; no JWT parsing in every service | Key rotation and audience/issuer discipline are real work |
| **Static routes, no discovery** | A five-process demo should start in one command | No failover or horizontal scaling without DNS/Kubernetes |
| **Refresh token stored as SHA-256** | A leaked database row does not leak a usable token | Rotation and revocation logic must be correct |
| **In-memory auth rate limit** | One dependency fewer for a demo | Per-instance only; production needs a shared counter |

## Money integrity

- `ledger_entries` is append-only in the demo: `direction`, `amount`, `balance_after`.
- A transfer writes one `DEBIT` and one `CREDIT` in the same transaction.
- The statement for a period uses `openingBalance + incoming − outgoing = closingBalance`; it is
  computed from ledger rows, not from a cached total.
- `transfers` and `ledger_entries` are linked by `transfer_id`; a row with `transfer_id IS NULL`
  is a deposit or opening balance and is served as `type=DEPOSIT`, counterparty `NOVA BANK`.

## Security model

- Identity signs access tokens with RS256 and publishes the public key at `/.well-known/jwks.json`.
- Gateway verifies signature, issuer and expiry; it removes client-supplied `X-User-*`,
  `X-Internal-Token` and `X-Gateway-Token` before injecting its own.
- Wallet Core refuses requests without the shared gateway token; `/internal/**` needs an internal
  token and is blocked at the edge.
- Refresh tokens are opaque, hashed at rest, rotated on every refresh and revocable.
- Passwords use BCrypt cost 12; registration enforces at least 10 characters with a letter and a digit.
- `/api/v1/auth/**` is rate-limited per address (default 10/min) and returns `429` with `Retry-After`.
- Fraud rules are explainable: every decision carries reason codes, so the UI can explain a block
  instead of showing “something went wrong”.

## Testing evidence

| Test | What it proves |
|---|---|
| `TransferConcurrencyTest` (Testcontainers, PostgreSQL 16) | Two concurrent debits cannot overdraw; an idempotent replay does not add a ledger row; the outbox payload has the fields the consumer needs |
| `TransferServiceTest` | Branch behaviour: PASS, BLOCK, fraud unavailable, replay, payload mismatch |
| `TransferCompletedListenerTest` | A duplicate Kafka delivery is ignored; two notifications per event |
| `ArchitectureTest` (Identity, Wallet, Notification) | Package boundaries and dependency direction |
| `JwtServiceTest` | RS256 signing, issuer/expiry, JWKS shape |
| `AuthRateLimitFilterTest` | 429 with `Retry-After` after the configured window |
| `TransactionFilterTest`, `TransactionMapperTest` | Cursor/filter parsing and ledger → API mapping |
| `GlobalExceptionHandlerTest` | Error codes and status mapping |
| `backend/scripts/smoke-test.sh` | End-to-end through the gateway, including notification delivery |

Commands:

```bash
cd backend && ./mvnw test        # unit + ArchUnit + Testcontainers
./scripts/smoke-test.sh          # requires the stack running
cd .. && npx tsc --noEmit && npm run build
```

CI runs the backend tests and the frontend build on every push:
[`.github/workflows/ci.yml`](.github/workflows/ci.yml).

## Observability

Local only: each service exposes Micrometer metrics at `/actuator/prometheus`; Prometheus and a
provisioned Grafana dashboard run with `./scripts/dev.sh --observability`. The public walkthrough
does **not** show live service status or Grafana. This is a deliberate choice: a portfolio page
should not turn internal telemetry into a public dependency.

## Production gaps (known, not hidden)

- TLS/mTLS between services and a secrets manager/KMS instead of dev keys in `signing_keys`.
- A shared rate-limit store (Redis) and a WAF in front of the gateway.
- BFF with an httpOnly session cookie; the demo keeps tokens in browser storage.
- Outbox relay monitoring, replay tooling and an operational runbook.
- Fraud review queue and case management for `FLAG` decisions.
- Real KYC/AML, card issuing, OTP, statements/PDF, audit log export, regulatory retention.
- Testcontainers for Kafka as well as PostgreSQL; contract tests between services.

## Five-minute demo script

1. Sign in with `0901000001 / Nova@123456`. Point at the balance board and the ledger-backed
   recent activity.
2. Transfer 500,000 ₫ to `0901000002`. Show the receipt, then the transaction detail with
   `balanceAfter`.
3. Double-submit the same request (or use the API with the same `Idempotency-Key`) and show the
   replay instead of a second ledger row.
4. Send an amount above the fraud block threshold, or five transfers in ten minutes, and read the
   reason code.
5. Open `/how-it-works` and walk the saga, the branch table and the test map. Then open
   `CASE_STUDY.md` for the trade-offs.

## Repository map

```
app/                         Next.js routes, public walkthrough at /how-it-works
components/                  shell, dashboard, Three.js scene with CSS fallback
lib/                         API client, formatting, theme, CSV export
backend/services/            gateway, identity, wallet-core, fraud, notification
backend/infra/               compose, Postgres init, Prometheus, Grafana
backend/scripts/             dev, stop, smoke-test
docs/system-architecture.md  sequences, idempotency, data model, API surface
docs/feature-diagrams.md     one Mermaid diagram per feature
design.md                    the locked visual system
```

## Next

The next engineering step would be contract tests between Wallet Core and its internal callers,
then replacing the static route table with Kubernetes DNS. Both are more valuable than adding
more screens.
