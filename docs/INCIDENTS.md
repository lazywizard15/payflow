# Incident Playbooks — Simulation

## 1. Duplicate payment rejected
**Symptom:** POST /api/v1/payments returns HTTP 409.

**Diagnosis:**
- Check whether the Idempotency-Key was reused with different payment details.
- Correlate the request using X-Correlation-Id.
- For simultaneous identical submissions, one writer may fail on unique index contention.

**Response:** Retry the exact payload with its original idempotency key. Never switch to a fresh key merely to work around an unknown timeout — that risks a logically duplicated payment.

## 2. MongoDB transaction unavailable
**Symptom:** API errors on transaction start; MongoDB reports that transactions are unsupported or replica set has no primary.

**Diagnosis:**
```bash
docker compose logs mongodb mongo-init
docker compose exec mongodb mongosh --eval 'rs.status()'
```

**Response:** Confirm rs0 initialization and PRIMARY readiness. Do not delete the Mongo volume to fix an unknown error; that would erase demo transactions.

## 3. Journal mismatch
**Symptom:** GET /api/v1/operations/reconcile returns one or more exceptions.

**Diagnosis:** Inspect GET /api/v1/payments/{id}/ledger and compare debit/credit values and currencies.

**Response:** Preserve the evidence and trace the originating payment. The current demo intentionally has no manual journal edit endpoint. Production remediation would require controlled compensating entries, audit approval, and independent review.

## Operational boundary
The endpoint offers a bounded internal consistency scan of 100 recent simulated records; it cannot prove end-to-end settlement with an external provider. The current demo has correlation IDs but no distributed tracing backend, automatic root-cause diagnosis or AI assistant.
