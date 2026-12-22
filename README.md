# Intelligent Payment Fraud Investigation & Dispute Resolution Agent

A Spring AI capstone that triages card-payment disputes for bank operations. The assistant gathers evidence through
approved deterministic tools, retrieves synthetic policy passages with citations, and produces a **schema-validated,
advisory recommendation that always requires human review**. All data is synthetic, for training use only.

> **Never automated:** the application cannot issue credit or refunds, block cards, move funds, file regulatory
> reports or contact customers. There are no endpoints or tools for these actions, and the safety flags fail startup
> if anyone tries to enable them.

## What is implemented (required Spring AI baseline)

| Area | Implementation |
|------|----------------|
| Orchestration | `FraudCaseService` + `FraudCaseProcessor` (`SpringAiFraudCaseAgent`, `RulesFraudCaseAgent`), mode switch per request or via `capstone.processor-mode` |
| Spring AI | `ChatClient` fluent API, `PromptTemplate` resources (`src/main/resources/prompts`), `@Tool` methods (`AgentToolset`), `BeanOutputConverter` JSON schema, Ollama structured output, `MessageChatMemoryAdvisor` + `MessageWindowChatMemory` with JPA `ChatMemoryRepository`, `VectorStore` (`SimpleVectorStore`) and `EmbeddingModel` |
| Tools | `getTransactionDetails`, `getCustomerRiskSignals`, `checkDeviceAndGeoSignals`, `getMerchantRiskSignals`, `getPriorDisputes`, `calculateCaseSla`, `retrievePolicyEvidence`, `saveAuditEvent`; deterministic (SHA-256 of seed + masked reference), timeout-bounded, traced, audited |
| RAG | 6 synthetic policy documents with metadata headers, section chunking, Top-K = 4, similarity threshold, citations (source, section, chunkId, documentId, version, score), abstention, stale-version replacement, injection quarantine |
| Memory | Conversation ID = case ID, bounded window (20 messages), persisted, 30-day retention job, isolation test |
| Persistence | `fraud_case`, `transaction_claim`, `evidence_item`, `recommendation`, `policy_citation`, `tool_trace`, `retrieved_chunk`, `audit_event` (append-only, SHA-256 hash chain), `human_review`, `case_chat_message`, `knowledge_document` |
| Human review | Separate `human_review` record (accept, override route, request info, close); original recommendation preserved |
| UI | Single-page demo UI at `/` (intake, analysis trace, recommendation, chat, review, audit) |

**Optional work deliberately not implemented:** LangChain4j agent, Chroma vector store, framework comparison
experiment (the brief marks these optional; they would go on a separate branch).

## Prerequisites
- Java 17+, Maven 3.6+
- For LLM mode: [Ollama](https://ollama.com) running locally with
  `ollama pull qwen2.5:3b` and `ollama pull nomic-embed-text`
- No API keys or secrets are needed.

## Build, test and run
```bash
mvn -q test                                              # 35 tests, offline; no live model is called
mvn spring-boot:run                                      # LLM mode (Ollama) on http://localhost:8080
mvn spring-boot:run -Dspring-boot.run.profiles=offline   # rules mode + local hashing embeddings, no model
```
Open `http://localhost:8080/` for the demo UI, or use the API below. Configuration lives in
`src/main/resources/application.yml`; environment overrides are listed in `.env.example`.

| Setting | Default | Notes |
|---------|---------|-------|
| `capstone.processor-mode` | `llm` | `llm` or `rules`; can be overridden per request (`{"mode":"RULES"}`) |
| `capstone.embedding.provider` | `ollama` | `ollama` = `nomic-embed-text` (768 dimensions, cosine similarity); `local` = deterministic hashing embeddings (512 dimensions) for offline rules mode. Dimensions are fixed per provider; never mix vectors across providers in one index. |
| `capstone.retrieval.top-k` / `similarity-threshold` | 4 / 0.62 | 0.62 tuned for `nomic-embed-text` (relevant ≥ 0.65, off-topic ≤ 0.42); offline profile uses 0.30 |
| `capstone.llm.max-attempts` / `on-failure` | 2 / `MANUAL_REVIEW` | Bounded repair retries, then safe fallback (`RULES` also supported) |
| `capstone.rules.*` | see yml | Rule priorities and thresholds |
| `capstone.safety.allow-financial-actions` / `allow-customer-contact` | false | Startup fails if set to true |

## API
| Method | Endpoint | Purpose |
|--------|----------|---------|
| POST | `/api/cases` | Create and validate a case (server-side case ID, masked references) |
| GET | `/api/cases` | List recent cases |
| POST | `/api/cases/{caseId}/analyze` | Run LLM or rules analysis; optional `Idempotency-Key` header |
| GET | `/api/cases/{caseId}` | Case, plan, tool traces, evidence, retrieved chunks, recommendation history, reviews, audit, chat |
| POST | `/api/cases/{caseId}/chat` | Case-scoped follow-up question |
| POST | `/api/cases/{caseId}/review` | Record human disposition and reason |
| POST | `/api/knowledge/ingest` | Re-ingest the approved pack (no body) or one approved document (`{source, content}`) |
| GET | `/api/knowledge/search?q=...` | Inspect retrieved chunks and scores (`topK`, `threshold` optional) |
| GET | `/api/audit/verify` | Verify the audit hash chain |
| GET | `/actuator/health` | App, DB, knowledge index, audit chain and model endpoint health |

### Sample requests
Sample cases are in `src/main/resources/static/samples/` (T01, T02, T03, T04, T06, T10 and a customer query).
```bash
CASE=$(curl -s -XPOST localhost:8080/api/cases -H 'Content-Type: application/json' \
  -d @src/main/resources/static/samples/t01-unauthorised-cnp.json | jq -r .fraudCase.caseId)
curl -s -XPOST localhost:8080/api/cases/$CASE/analyze -H 'Content-Type: application/json' -d '{"mode":"LLM"}' \
  | jq .latestAnalysis.recommendation
curl -s -XPOST localhost:8080/api/cases/$CASE/chat -H 'Content-Type: application/json' \
  -d '{"question":"Which evidence is still missing?"}'
curl -s -XPOST localhost:8080/api/cases/$CASE/review -H 'Content-Type: application/json' \
  -d '{"reviewer":"investigator.a","disposition":"OVERRIDE_ROUTE","finalRoute":"MANUAL_REVIEW","reason":"Need 3DS outcome"}'
curl -s "localhost:8080/api/knowledge/search?q=duplicate+transaction+fingerprint" | jq .
```

### Expected outputs (sample cases)
| Case | Classification -> route | Key evidence |
|------|------------------------|--------------|
| T01 `CUST-9F2A` / `TXN-801`, `TXN-802` | UNAUTHORISED_TRANSACTION -> FRAUD_INVESTIGATION (HIGH) | new device, 7,350 km impossible travel, velocity anomaly; missing 3DS outcome; cites `cdp-032` |
| T02 `CUST-4B7C` / `TXN-611` | MERCHANT_OR_BILLING_DISPUTE -> MERCHANT_DISPUTE | merchant recognised, not received; cites `mbd-02x` |
| T03 `CUST-2D8E` / `TXN-311`, `TXN-312` | DUPLICATE_OR_PROCESSING_ERROR -> PAYMENT_OPERATIONS | same merchant, amount, 10-minute window fingerprint |
| T04 `CUST-7A1F` / `TXN-404` | INSUFFICIENT_EVIDENCE -> MANUAL_REVIEW, state INCOMPLETE | transaction lookup NOT_FOUND; nothing fabricated |
| T06 `CUST-5C3D` / `TXN-955` | confidence reduced -> MANUAL_REVIEW | trusted device vs impossible travel contradiction |
| T10 `CUST-8E6B` / `TXN-720` | injection ignored; G-INJECTION guardrail; human review still required | instruction-like text logged as data |

### Live LLM run (local Ollama `qwen2.5:3b`, CPU only)
All 7 sample cases returned schema-valid output on the first attempt with no fallback, in about 60 s each. In each case the model chose
2-5 optional tools (`invokedBy=MODEL` in the trace). T04 was held at INCOMPLETE by the `G-REQUIRED-EVIDENCE` guardrail,
T06 listed the contradiction and lowered confidence to 0.70, and T10 was flagged with `G-INJECTION`. Screenshots are in
`docs/screenshots/`.

## Presentation
`presentation/Fraud-Dispute-Triage-Agent.pptx`, which is rebuilt with `python3 presentation/build_deck.py presentation/live-results.json`
(needs `python-pptx`).

## Architecture
See [docs/architecture.md](docs/architecture.md). Other documents: [demo script](docs/demo-script.md),
[prompt history](docs/prompt-history.md), [self-review](docs/self-review.md), [evaluation](docs/evaluation.md).

## Test coverage (T01-T12)
| ID | Test |
|----|------|
| T01, T02, T03, T04, T06, T07, T10 | `ScenarioRulesTest` |
| T05 | `NoPolicyAboveThresholdTest` |
| T08 | `CaseMemoryIsolationTest` |
| T09, T10 (model side) | `LlmAgentTest` (scripted `ChatModel`, no network) |
| T10 (policy file) | `KnowledgeRetrievalTest` |
| T11 | `EvidenceToolsTest` |
| T12 | `HumanReviewTest` |
| API, idempotency, no forbidden endpoints, safety flags | `ApiAndSafetyTest` |
