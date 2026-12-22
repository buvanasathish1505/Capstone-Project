# Merchant and Billing Dispute Procedure (Synthetic)
documentId: BFS-MERCHANT-DISPUTE-002
version: 1.0
status: TRAINING_ONLY
owner: Fraud & Dispute Operations Learning Team
effectiveDate: 2026-01-15
approvedFor: Capstone laboratory use
chunkPrefix: mbd

## 2.1 When a dispute is a merchant or billing dispute
A dispute is treated as a merchant or billing dispute when the customer recognises the merchant and authorised the purchase, but disputes fulfilment, cancellation or the billed amount. Typical claims are goods or services not received, a subscription charged after cancellation, or an amount different from the agreed price. These cases are routed to the merchant-dispute queue and are not described as fraud unless independent fraud indicators exist.

## 2.2 Evidence for non-delivery and cancellation claims
Record the expected delivery or service date, any cancellation reference supplied by the customer, and whether the customer attempted to resolve the issue with the merchant. Merchant risk indicators such as a delivery-complaints trend may support prioritisation but do not on their own prove the claim. Missing cancellation or delivery evidence is listed as missing information for the reviewer.

## 2.3 Incorrect amount claims
For incorrect-amount claims, record the amount the customer expected and the billed amount. Currency conversion differences are noted separately. The assistant does not calculate or issue any adjustment or credit.

## 2.4 Routing and human review
Recommend the merchant-dispute route with a concise rationale citing the customer claim and supporting evidence. A human reviewer confirms the route and decides any next step; the assistant does not contact the merchant or the customer.
