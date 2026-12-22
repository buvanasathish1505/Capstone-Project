# Duplicate Transaction Handling Guide (Synthetic)
documentId: BFS-DUPLICATE-003
version: 1.0
status: TRAINING_ONLY
owner: Payment Operations Learning Team
effectiveDate: 2026-02-01
approvedFor: Capstone laboratory use
chunkPrefix: dup

## 1.1 Duplicate transaction fingerprint
A possible duplicate or processing error exists when two transactions share the same merchant, amount and currency and were authorised within a short window (for training, ten minutes). This combination is called the transaction fingerprint. A matching fingerprint is evidence of a possible duplicate, not proof; terminal retries and split shipments can produce similar patterns.

## 1.2 Routing duplicate or processing errors
When a duplicate fingerprint is found, recommend the payment-operations queue. Cite the fingerprint match and both transaction references as evidence. Fraud routing is not appropriate solely because a charge appears twice.

## 1.3 Evidence to record
Record both transaction references, their statuses, timestamps and authentication methods, and any merchant incident flags such as a reported terminal retry problem. If only one of the transactions can be located, list the other as missing evidence.

## 1.4 Out-of-scope actions
The assistant never reverses a transaction, issues a refund or adjusts a balance. Payment operations staff decide and perform any correction outside the capstone application.
