# PayFlow — Enterprise Payments & Operations Console

**Full-stack payments portfolio project (development branch; not production ready).**

A simulated payment processing platform built with **Java 21, Spring Boot, Angular 19, MongoDB, JasperReports and Docker**. Focused on transaction consistency, idempotency, payment investigation, PDF reporting and observability fundamentals relevant to enterprise full-stack / L3 production support roles.

> **Safety:** Synthetic data only. Do not use real bank or card credentials. This is not a real payment processor, bank account system, PCI-DSS-compliant implementation, or publicly deployable service.

## Implemented
- Java 21 / Spring Boot REST API with request validation
- MongoDB-backed payment storage with unique merchant-scoped idempotency keys
- Payment lifecycle: create, authorize, capture, settle, fail and cancel with invalid transitions rejected
- Merchant-scoped synthetic available and held balances; atomic authorization holds prevent overspending
- MongoDB transaction: payment state, account balances and capture journal entries move together
- Deterministic request fingerprint and safe replay of existing payments
- Responsive Angular console: payment overview, account setup, guided payment creation and journal investigation
- Demo account management with explicit synthetic starting balances; payment forms choose from existing accounts
- Downloadable **JasperReports** transaction PDFs (latest 500 payments)
- Journal consistency checks (latest 100 payments; not external settlement reconciliation)
- Correlation IDs in logs and response headers for troubleshooting
- Docker Compose, unit tests and GitHub Actions build definition

## Quick start

Prerequisites: Docker Engine / Docker Desktop with Compose.

```bash
docker compose up --build -d
docker compose ps
```

Open **http://localhost:4200** for Angular and check **http://localhost:8080/actuator/health** for Spring Boot.

The first boot initializes a single-node MongoDB replica set so multi-document transactions are possible.
Compose seeds synthetic `demo-shop` accounts: `buyer-1` starts with USD 1,000.00 and `merchant-1` starts at USD 0.00. Seeding is local-demo-only and can be disabled with `PAYFLOW_DEMO_SEED_ENABLED=false`.

The console’s **Accounts** view can add additional synthetic accounts, such as `declan` or `rice`, with an explicit starting balance. Account IDs must exist before they can send or receive funds. New payment forms select from those accounts and refresh the idempotency key when request details change.

### Create a demo payment

```bash
curl -i http://localhost:8080/api/v1/payments \
  -H 'Content-Type: application/json' \
  -H 'X-Merchant-Id: demo-shop' \
  -H 'Idempotency-Key: order-1001' \
  -d '{"sourceAccount":"buyer-1","destinationAccount":"merchant-1","amount":42.50,"currency":"USD"}'
```

Creation returns a `CREATED` payment without moving balances. Use its ID to advance the simulated lifecycle:

```bash
curl -i -X POST http://localhost:8080/api/v1/payments/PAYMENT_ID/authorize -H 'X-Merchant-Id: demo-shop'
curl -i -X POST http://localhost:8080/api/v1/payments/PAYMENT_ID/capture -H 'X-Merchant-Id: demo-shop'
curl -i -X POST http://localhost:8080/api/v1/payments/PAYMENT_ID/settle -H 'X-Merchant-Id: demo-shop'
```

Authorization moves funds from available to held. Capture consumes the source hold, credits the destination as held, and writes the balanced debit/credit journal. Settlement releases the destination hold to available. Cancel or fail an authorized payment to release its source hold. Same key + same payload returns the same payment; key + different payload returns HTTP 409.

### API

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/v1/payments` | Create a demo payment |
| POST | `/api/v1/payments/{id}/authorize` | Reserve source funds |
| POST | `/api/v1/payments/{id}/capture` | Post the transfer and journal |
| POST | `/api/v1/payments/{id}/settle` | Release destination funds |
| POST | `/api/v1/payments/{id}/cancel` | Cancel and release any source hold |
| POST | `/api/v1/payments/{id}/fail` | Mark failed and release any source hold |
| GET | `/api/v1/payments/{id}` | Fetch a merchant-scoped payment |
| GET | `/api/v1/payments/{id}/ledger` | Fetch its debit and credit |
| GET | `/api/v1/operations/accounts` | Synthetic account balances |
| POST | `/api/v1/operations/accounts` | Create a USD demo account with a synthetic starting balance |
| GET | `/api/v1/operations/payments` | Latest 50 merchant payments |
| GET | `/api/v1/operations/reconcile` | Recent journal integrity checks |
| GET | `/api/v1/reports/payments.pdf` | JasperReports PDF |
| GET | `/actuator/health` | Health check |

Create an additional synthetic account from the console’s **Accounts** view or with the API:

```bash
curl -i http://localhost:8080/api/v1/operations/accounts \
  -H 'Content-Type: application/json' \
  -H 'X-Merchant-Id: demo-shop' \
  -d '{"accountNumber":"declan","currency":"USD","initialBalance":500.00}'
```

### Local tests / builds

```bash
cd backend && mvn test
cd ../frontend && npm install && npm run build
```

GitHub Actions is configured to compile/test the backend and build the Angular UI when branch permissions allow workflows.

## Verification status

- Backend unit tests: **16 passed** using Maven 3.9 and Java 21 in Docker.
- Angular production bundle: **passed** in the project’s Node 22 Docker build stage.
- Local Compose API and console rebuilt; API health endpoint returned HTTP 200.
- Safari walkthrough passed for account creation and the create → authorize → capture → settle payment flow, including balanced debit/credit entries. This was a manual browser walkthrough, not a Playwright run.

## Known limitations

The payment engine simulates an internal transfer, not a bank settlement. Merchant scoping currently uses the caller-supplied `X-Merchant-Id` header and is not authentication; all endpoints remain public and must not be deployed to a public endpoint. Settlement is an internal balance release, not an external network confirmation. Concurrent first writes may return 409 while another request commits; retry with the same key. PDF reporting has no authentication.

The host currently has Node 26, which Angular 19 does not support; use the Node 22 Docker build for a repeatable frontend build. See the [runbook](docs/RUNBOOK.md) for troubleshooting.

## Planned extensions
- JWT authentication with operator/merchant roles and scoped queries
- Immutable reversals / refunds, balance checks, and formal settlement-file reconciliation
- Integration and concurrency tests using Testcontainers
- Grafana/Loki dashboards, fault injection and incident workflows
- Security hardening, load testing, and only then measured performance claims

[Architecture](docs/ARCHITECTURE.md) · [Operational runbook](docs/RUNBOOK.md)
