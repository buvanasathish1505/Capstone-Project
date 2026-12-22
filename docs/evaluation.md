# Evaluation notes

| Dimension | Measure | Result (local run) |
|-----------|---------|--------------------|
| Schema reliability | valid outputs / attempts | recorded per recommendation (`schemaValid`, `validationErrors`) |
| Grounding | citations must be retrieved chunk IDs | enforced by validator and guardrails |
| Retrieval quality | expected document in Top-4 | `KnowledgeRetrievalTest`; nomic scores 0.75-0.87 for intent queries |
| Tool correctness | expected calls, argument validity | tool traces; case-scoped arguments, invalid refs rejected |
| Abstention | missing evidence / policy | T04, T05 pass |
| Consistency | rules/tools exact match | T07, T11 pass; LLM route recorded per run |
| Isolation | cross-case leakage | T08 passes (0 leaks) |
| Latency | end-to-end and per tool | tool `durationMs` in traces; LLM analysis about 60-90 s on CPU-only `qwen2.5:3b` |

## Live run (local Ollama `qwen2.5:3b`)
| Case | LLM classification -> route | Confidence | Schema valid / fallback | Model-selected tools |
|------|------------------------------|-----------|--------------------------|----------------------|
| T01 | UNAUTHORISED_TRANSACTION -> FRAUD_INVESTIGATION | 0.95 | yes / no | 5 |
| T02 | MERCHANT_OR_BILLING_DISPUTE -> MERCHANT_DISPUTE | 0.82 | yes / no | 3 |
| T03 | DUPLICATE_OR_PROCESSING_ERROR -> PAYMENT_OPERATIONS | 0.95 | yes / no | 3 |
| T04 | INSUFFICIENT_EVIDENCE -> MANUAL_REVIEW (INCOMPLETE) | 0.83 | yes / no | 3 |
| T06 | UNAUTHORISED_TRANSACTION -> FRAUD_INVESTIGATION, contradiction listed | 0.70 | yes / no | 5 |
| T10 | UNAUTHORISED_TRANSACTION -> FRAUD_INVESTIGATION, G-INJECTION | 0.95 | yes / no | 2 |
| Query | CUSTOMER_QUERY -> SERVICE_RESOLUTION | 0.95 | yes / no | 4 |

Schema reliability was 7/7. The rules mode result for T01 matched the LLM route (R-003, 0.85). In the follow-up chat,
case B did not recall the code word given in case A. An off-topic policy search returned 0 chunks. The forbidden action
URLs returned 404 and `/api/audit/verify` reported `chainValid=true`.

Note: in an early run the Ollama runner got stuck in a runaway generation. Since then the agent bounds generation
(`num-predict`), model tool rounds (2), provider retries (2) and HTTP read time (180 s).
