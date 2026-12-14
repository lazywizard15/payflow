# PayFlow Operational Runbook

All accounts, payments and transactions are synthetic. This is a local demo, not a financial system.
The Compose profile seeds `demo-shop/buyer-1` with USD 1,000.00 and `demo-shop/merchant-1` with USD 0.00. API read and lifecycle requests use `X-Merchant-Id: demo-shop`; this header scopes demo queries but does not authenticate the caller.

## Payment lifecycle
New requests start in `CREATED`. Authorize to place an available-balance hold, capture to post a balanced journal and move funds into the destination hold, then settle to release the destination hold. Cancel or fail before capture to release a source hold. Invalid transitions return HTTP 409. A created request does not reserve funds until it is authorized.

```bash
curl -X POST http://localhost:8080/api/v1/payments/PAYMENT_ID/authorize -H 'X-Merchant-Id: demo-shop'
curl -X POST http://localhost:8080/api/v1/payments/PAYMENT_ID/capture -H 'X-Merchant-Id: demo-shop'
curl -X POST http://localhost:8080/api/v1/payments/PAYMENT_ID/settle -H 'X-Merchant-Id: demo-shop'
```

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
Call `GET /api/v1/operations/reconcile` with `X-Merchant-Id: demo-shop`. It checks up to 100 recent merchant payments for exactly one matching debit and one credit of equal amounts. Created and authorized payments are expected to have no journal. It is an internal journal consistency check, **not bank settlement reconciliation**.

## PDF reports
Call `GET /api/v1/reports/payments.pdf` with `X-Merchant-Id: demo-shop` or click Download PDF in the Angular dashboard. The generated JasperReports PDF contains up to 500 recent merchant payments.

## Troubleshooting limitations
This is an unsecured local development demonstration: no real credentials, real transfers, production access controls, persistent audit immutability guarantees, or remote AI analysis are implemented. Never expose it to the public internet.
