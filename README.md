# Nova Bank

[![CI](https://github.com/dungmai1/nova-bank/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/dungmai1/nova-bank/actions/workflows/ci.yml)

Internet banking demo: Next.js 16 UI + Spring Boot microservices.

**Engineering review:**
- Open [`/how-it-works`](app/how-it-works/page.tsx) after `npm run dev` — architecture, transfer saga, screen → API → service → table → test map. Static, no live telemetry.
- [`CASE_STUDY.md`](CASE_STUDY.md) — decisions, trade-offs, failure behaviour and production gaps.
- [`docs/system-architecture.md`](docs/system-architecture.md) — sequences, idempotency, ledger, outbox and security.
- [`docs/feature-diagrams.md`](docs/feature-diagrams.md) — one Mermaid diagram per feature.
- Tests: `cd backend && ./mvnw test`, `./scripts/smoke-test.sh`, `npx tsc --noEmit && npm run build`.

## Repo map

- `app/`, `components/`, `lib/` — Next.js frontend: login, dashboard, accounts, transfer, beneficiaries, transactions, statements, cards, notifications, profile, security, settings, login history
- `backend/` — API Gateway, Identity Service, Wallet Core, Notification Service, Fraud Service
- `design.md` — the locked UI system and screen map
- `docs/system-architecture.md` — transfer saga, idempotency, ledger, outbox, notifications, security

Notifications are read from the server (Kafka consumer + `notification_db`), not from local storage.

## Run

```bash
# 1. Backend (Postgres + Kafka + 5 services)
cd backend && ./scripts/dev.sh

# Optional: Prometheus (:9090) + Grafana (:3005, admin/admin)
./scripts/dev.sh --observability

# 2. Frontend
npm install
npm run dev   # http://localhost:3002
```

All authenticated screens share one shell; `/forgot-password` is public. Read [`design.md`](design.md) before adding a screen.

Demo login: `0901000001` / `Nova@123456`.

Full details: [`backend/README.md`](backend/README.md).
