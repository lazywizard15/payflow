# PayFlow Architecture

## Architecture
A Spring Boot modular monolith persists payment records and a two-entry journal in a MongoDB replica set. Angular communicates with the Spring Boot API through an Nginx reverse proxy. JasperReports renders PDF exports. HTTP correlation IDs support troubleshooting.

## Consistency and idempotency
A unique MongoDB compound index on (merchantId, idempotencyKey) prevents duplicate records per merchant. Normalized payment details are hashed into an SHA-256 fingerprint using length-prefixed UTF-8 fields, so account identifiers containing punctuation cannot create delimiter collisions. On replay, the stored payment fields are compared directly (with decimal amounts compared by numeric value); equal content returns the existing payment and mismatched content is rejected. Comparing stored fields also preserves replay behavior for records created with the earlier delimiter-based fingerprint. Payment creation, authorization holds, capture postings and settlement releases each run in a MongoDB transaction.

During the first concurrent submission of the same key, the losing writer can receive HTTP 409. That writer should retry the identical request after the winning transaction commits.

## Accounting model limitations
The first implementation supports USD only, with amounts limited to two decimal places. MongoDB stores monetary `BigDecimal` fields as BSON Decimal128 so balance increments remain numeric. When demo seeding is enabled, startup converts older string-encoded monetary fields in accounts, payments and ledger entries to Decimal128 without deleting records. Accounts have separate available and held balances. Authorization atomically moves source funds from available to held. Capture removes the source hold, places the same amount on hold at the destination, and records one debit and one credit. Settlement releases the destination hold into available funds. Cancel and fail release an authorization hold. Account updates use conditional MongoDB writes and run in the same transaction as the payment state change.

The lifecycle is `CREATED -> AUTHORIZED -> CAPTURED -> SETTLED`; `CREATED` or `AUTHORIZED` may also end as `CANCELLED` or `FAILED`. Repeating the current or a later successful action is idempotent; invalid transitions return HTTP 409. Journal entries are created at capture and remain unchanged afterward. The local demo seeds `demo-shop/buyer-1` with USD 1,000.00 and `demo-shop/merchant-1` with USD 0.00 when `PAYFLOW_DEMO_SEED_ENABLED=true`.

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> AUTHORIZED
    CREATED --> CANCELLED
    CREATED --> FAILED
    AUTHORIZED --> CAPTURED
    AUTHORIZED --> CANCELLED
    AUTHORIZED --> FAILED
    CAPTURED --> SETTLED
```

This is a synthetic internal accounting model. Settlement only releases a local hold; it does not confirm an external bank or card network settlement. The API currently scopes records using the caller-supplied `X-Merchant-Id` header, which is not authentication and must not be trusted in a public deployment.

## Reconciliation limitations
The `/api/v1/operations/reconcile` endpoint inspects 100 recent merchant records for one matched debit and credit of the original amount. Created and authorized records are expected to have no journal yet. It does not match external settlement statements.

## Security and deployment
No identity verification, tenant isolation, secrets management, audit immutability or payment credential vault exists. All routes are currently public **for localhost demonstration only**. Never deploy this service publicly.

## Verification status
Source was committed through GitHub integration; package builds and runtime tests remain to be confirmed by CI or local execution. Metrics are intentionally absent until measured.
