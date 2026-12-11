# PayFlow — Enterprise Payments & Reconciliation (Work in Progress)

Portfolio project aligned with full-stack Java/Spring Boot/Angular engineering and L3 operational support. **Simulation only: no real money, cardholder data or banking connections.**

## Implemented on the foundation branch
- Java 21 / Spring Boot REST API
- MongoDB payment repository with a unique merchant-scoped idempotency key
- Atomic MongoDB transaction inserting one payment and a two-entry debit/credit ledger
- Input validation and deterministic request fingerprint checks
- Docker Compose for MongoDB replica set and API
- Health endpoint

## Quick start

Prerequisites: Docker with Compose.

```bash
docker compose up --build -d
curl http://localhost:8080/actuator/health
```

A payment request:

```bash
curl -i http://localhost:8080/api/v1/payments \
  -H 'Content-Type: application/json' \
  -H 'X-Merchant-Id: demo-shop' \
  -H 'Idempotency-Key: order-1001' \
  -d '{"sourceAccount":"buyer-1","destinationAccount":"merchant-1","amount":42.50,"currency":"USD"}'
```

Repeat with the same headers/body to retrieve the same payment; reuse the key with a different body to receive HTTP 409.

Retrieve the returned `id` using `GET /api/v1/payments/{id}` and inspect the two journal rows at `GET /api/v1/payments/{id}/ledger`.

**Important:** MongoDB must advertise a replica-set host address reachable by both the API container and any client. The supplied Compose configuration is designed for container-to-container requests; local host-side MongoDB tools may require a separate advertised-host configuration.

## Project status
This is an initial foundation commit, not a finished production application. Angular, JasperReports, reconciliations, operational monitoring, authentication and systematic concurrency benchmarks are still pending. Do not describe any of those as implemented or claim transaction throughput/availability without reproducible results.

See [architecture and limitations](docs/ARCHITECTURE.md).
