# PayFlow Architecture

## Initial implementation
A Spring Boot modular monolith backed by MongoDB replica-set transactions. One request atomically inserts a payment and two ledger entries. A compound unique index on (merchantId, idempotencyKey) prevents duplicate payment creation. Requests are identified by a normalized SHA-256 fingerprint. This is a **simulation**, not a real payment gateway.

## Important constraints
- MongoDB multi-document transactions require a replica set.
- The demonstration ledger stores direction and amount but does not yet enforce available balances.
- Unique-key contention returns HTTP 409 with safe retry instructions; it does not currently replay a concurrent winner automatically.
- Simulated transfer completion is not settlement with an external financial institution.
- This is *not* PCI-DSS-compliant or suitable for storing real payment credentials.

## Roadmap
1. Angular dashboard and transaction explorer.
2. Refunds, immutable reversal entries and account balances.
3. Reconciliation and synthetic bank statement matching.
4. JasperReports, audit trail and incident investigation.
5. Authentication, roles, operational controls and observability.
6. Integration, concurrency, mutation and load tests.
