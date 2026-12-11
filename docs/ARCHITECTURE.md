# PayFlow Architecture

## Architecture
A Spring Boot modular monolith persists payment records and a two-entry journal in a MongoDB replica set. Angular communicates with the Spring Boot API through an Nginx reverse proxy. JasperReports renders PDF exports. HTTP correlation IDs support troubleshooting.

## Consistency and idempotency
A unique MongoDB compound index on (merchantId, idempotencyKey) prevents duplicate records per merchant. Normalized payment details are hashed into an SHA-256 fingerprint. On replay, equal content returns the existing payment; mismatched content is rejected. The payment record and two ledger entries are written in a MongoDB transaction.

During the first concurrent submission of the same key, the losing writer can receive HTTP 409. That writer should retry the identical request after the winning transaction commits.

## Accounting model limitations
The journal debits one source account and credits another, but account balances and overdraft rules are not yet enforced. Account identifiers are arbitrary synthetic strings. Payment status COMPLETED means stored internally, not settled by a bank or card network.

## Reconciliation limitations
The `/api/v1/operations/reconcile` endpoint inspects 100 recent records for one matched debit and credit of the original amount. It does not yet match external settlement statements.

## Security and deployment
No identity verification, tenant isolation, secrets management, audit immutability or payment credential vault exists. All routes are currently public **for localhost demonstration only**. Never deploy this service publicly.

## Verification status
Source was committed through GitHub integration; package builds and runtime tests remain to be confirmed by CI or local execution. Metrics are intentionally absent until measured.
