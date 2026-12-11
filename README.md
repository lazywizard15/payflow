# PayFlow — Enterprise Payments & Operations Console

**Full-stack payments portfolio project (development branch; not production ready).**

A simulated payment processing platform built with **Java 21, Spring Boot, Angular 19, MongoDB, JasperReports and Docker**. Focused on transaction consistency, idempotency, payment investigation, PDF reporting and observability fundamentals relevant to enterprise full-stack / L3 production support roles.

> **Safety:** Synthetic data only. Do not use real bank or card credentials. This is not a real payment processor, bank account system, PCI-DSS-compliant implementation, or publicly deployable service.

## Implemented
- Java 21 / Spring Boot REST API with request validation
- MongoDB-backed payment storage with unique merchant-scoped idempotency keys
- MongoDB transaction: payment record plus exactly two debit/credit journal entries
- Deterministic request fingerprint and safe replay of previously completed payments
- Angular console: payment submission, transaction overview and journal investigation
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

### Create a demo payment

```bash
curl -i http://localhost:8080/api/v1/payments \
  -H 'Content-Type: application/json' \
  -H 'X-Merchant-Id: demo-shop' \
  -H 'Idempotency-Key: order-1001' \
  -d '{"sourceAccount":"buyer-1","destinationAccount":"merchant-1","amount":42.50,"currency":"USD"}'
```

Same key + same payload returns the same payment; key + different payload returns HTTP 409.

### API

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/v1/payments` | Create a demo payment |
| GET | `/api/v1/payments/{id}` | Fetch a payment |
| GET | `/api/v1/payments/{id}/ledger` | Fetch its debit and credit |
| GET | `/api/v1/operations/payments` | Latest 50 payments |
| GET | `/api/v1/operations/reconcile` | Recent journal integrity checks |
| GET | `/api/v1/reports/payments.pdf` | JasperReports PDF |
| GET | `/actuator/health` | Health check |

### Local tests / builds

```bash
cd backend && mvn test
cd ../frontend && npm install && npm run build
```

GitHub Actions is configured to compile/test the backend and build the Angular UI when branch permissions allow workflows.

## Known limitations

The payment engine simulates an internal transfer, not a bank settlement. It does not enforce account balances, verify merchant identity, or authenticate clients. Concurrent first writes may return 409 while another request commits; retry with the same key. PDF reporting has no authorization. Do not publish or deploy it to a public endpoint.

Spring Boot and frontend builds have **not yet been verified in this authoring environment**. Check GitHub Actions for build results and the [runbook](docs/RUNBOOK.md) for troubleshooting.

## Planned extensions
- JWT authentication with operator/merchant roles and scoped queries
- Immutable reversals / refunds, balance checks, and formal settlement-file reconciliation
- Integration and concurrency tests using Testcontainers
- Grafana/Loki dashboards, fault injection and incident workflows
- Security hardening, load testing, and only then measured performance claims

[Architecture](docs/ARCHITECTURE.md) · [Operational runbook](docs/RUNBOOK.md)
