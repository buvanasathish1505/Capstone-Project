# Card-Not-Present Dispute Procedure (Synthetic)
documentId: BFS-CARD-DISPUTE-001
version: 1.0
status: TRAINING_ONLY
owner: Fraud & Dispute Operations Learning Team
effectiveDate: 2026-01-15
approvedFor: Capstone laboratory use
chunkPrefix: cdp

## 1.1 Purpose and scope
This training procedure describes how an analyst triages a disputed card-not-present (CNP) transaction such as an e-commerce, mail-order or recurring payment. It covers evidence collection, routing and the human-review boundary. It does not authorise refunds, card blocks, credits or customer contact; those remain manual decisions outside the assistant.

## 3.1 Intake checks for card-not-present disputes
Confirm that the case contains a masked customer reference, each disputed transaction reference, amount, currency, merchant reference and channel. Record whether the customer still possesses the card and whether the customer recognises the merchant. If the transaction cannot be located in the ledger, the case must not be classified as fraud or as a merchant dispute; record the missing transaction evidence and route to manual review.

## 3.2 Unrecognised card-not-present transaction
When the customer does not recognise a card-not-present transaction, collect device, location and authentication evidence before recommending a route. Indicators that support unauthorised use include a new or unregistered device, a location inconsistent with recent customer activity, unusual e-commerce velocity and a merchant with an elevated dispute profile. When two or more independently sourced high-severity indicators are present, recommend the fraud-investigation queue. The authentication challenge outcome (for example 3-D Secure result) must be recorded; if it is unavailable, list it as missing information rather than assuming an outcome. The recommendation remains advisory and requires human review.

## 3.3 Card in customer possession
If the customer still holds the physical card, the dispute is more consistent with compromised card details than with a lost or stolen card. Do not request card return. Note card possession as a fact supplied by the customer, not as tool evidence.

## 3.4 Pending versus posted transactions
Pending and posted transactions are reviewed together when they share the same merchant and dispute reason. The analyst records the status of each transaction. The assistant must not reverse, cancel or hold a pending authorisation; any such action is a manual operation outside the capstone scope.
