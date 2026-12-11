# PayFlow Operational Runbook

All accounts, payments and transactions are synthetic. This is a local demo, not a financial system.

## Health
```bash
curl http://localhost:8080/actuator/health
docker compose logs --tail=100 api
```

## Correlation IDs
Every API response includes `X-Correlation-Id`. Send your own safe `X-Correlation-Id` value to correlate calls with the application log pattern `[trace=...]`.

## Duplicate request / HTTP 409
A request that reuses an idempotency key with different payment details fails with HTTP 409. Use a new key for a distinct payment. A simultaneous identical request may also produce a 409 while the other transaction commits; retry the *same* key and payload.

## Ledger exceptions
Call `GET /api/v1/operations/reconcile`. It checks up to 100 recent payments for exactly one matching debit and one credit of equal amounts. It is an internal journal consistency check, **not bank settlement reconciliation**.

## PDF reports
Call `GET /api/v1/reports/payments.pdf` or click Download PDF in the Angular dashboard. The generated JasperReports PDF contains up to 500 recent demo payments.

## Troubleshooting limitations
This is an unsecured local development demonstration: no real credentials, real transfers, production access controls, persistent audit immutability guarantees, or remote AI analysis are implemented. Never expose it to the public internet.
