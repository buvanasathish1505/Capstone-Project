# Architecture

![Logical architecture](architecture.png)

```
 EXPERIENCE      REST API (FraudCaseController, KnowledgeController) + static demo UI (/)
                   | validated DTOs, stable ApiError contract
 ORCHESTRATION   FraudCaseService ── InvestigationPlanner ── EvidenceCollector ── RecommendationGuardrails
                   |  state machine (NEW→ENRICHING→READY_FOR_REVIEW/INCOMPLETE→UNDER_REVIEW→RESOLVED/CLOSED, ERROR)
                   |  ProcessorRegistry selects a FraudCaseProcessor by mode
 AI              SpringAiFraudCaseAgent (ChatClient + @Tool AgentToolset + PromptTemplate + BeanOutputConverter)
                 RulesFraudCaseAgent (deterministic, no model)      CaseChatService (MessageChatMemoryAdvisor)
 KNOWLEDGE       PolicyKnowledgeService: parse headers → section chunks → EmbeddingModel → SimpleVectorStore
                   Top-K + similarity threshold, citations, abstention, version replacement, injection quarantine
 TOOLS           EvidenceTools (8 approved tools) via ToolExecutor: allow-list, timeout, request hash, trace, audit
                   SyntheticDataSource: fixtures + SHA-256(seed|namespace|maskedRef) derived values
 DATA            H2 + JPA + Flyway: cases, claims, evidence, recommendations, citations, tool traces,
                   retrieved chunks, human reviews, chat memory, knowledge documents, hash-chained audit events
```

## Analysis flow (plan → act → observe → decide → validate)
1. **Plan** - `InvestigationPlanner` derives an initial intent from controlled intake fields and lists required and
   optional tools plus policy queries. The plan is audited (`PLAN_CREATED`) and shown in the trace.
2. **Act (orchestrator)** - required evidence is always collected deterministically: transaction lookups, customer
   risk, device/geo (for unauthorised claims) and policy retrieval. Rules mode also runs the optional tools.
3. **Act (model)** - in LLM mode the model receives the case summary, plan and evidence, and selects optional tools
   through Spring AI tool calling. `AgentToolset` scopes every tool to the current case, limits calls (8), redacts
   arguments and routes calls through the same traced path (`invokedBy=MODEL`).
4. **Decide** - a second `ChatClient` call renders `decide.st` with tool evidence, retrieved policy context
   (delimited, untrusted), missing information, contradictions and the JSON schema; Ollama structured output
   (`format` = JSON schema) and temperature 0 are used.
5. **Validate** - `RecommendationValidator` rejects unknown enums, inconsistent routes, missing evidence, uncited
   policy claims, citations that were not retrieved, `humanReviewRequired != true` and claims of completed
   financial/customer actions. Errors trigger one repair prompt (max 2 attempts), then a manual-review fallback.
6. **Guardrails** - `RecommendationGuardrails` (application-owned) re-derives citation metadata, merges missing
   information and contradictions, forces manual review for missing required evidence or absent policy, lowers
   confidence for contradictions, records injection indicators and enforces `humanReviewRequired=true`.
7. **SLA + persist** - `calculateCaseSla` runs on the final route; recommendation, citations, evidence, retrieved
   chunks and the configuration/prompt/model versions are stored; state moves to `READY_FOR_REVIEW` or
   `INCOMPLETE`.

## Processor modes
| | LLM (`SpringAiFraudCaseAgent`) | Rules (`RulesFraudCaseAgent`) |
|---|---|---|
| Model dependency | Ollama `qwen2.5:3b` | none |
| Tool selection | model selects optional tools | orchestrator runs all eligible tools |
| Output | validated JSON → domain record | rule IDs fired + input facts |
| Failure | bounded retry → manual review (or rules) | n/a, deterministic |
| Contract | `FraudCaseProcessor.analyze(FraudCaseContext)` | same |

Rules (priority order, configurable): R-001 missing required evidence → INSUFFICIENT_EVIDENCE; R-002 duplicate
fingerprint → PAYMENT_OPERATIONS; R-003 ≥2 high-severity signals from ≥2 independent tools → FRAUD_INVESTIGATION;
R-004 recognised merchant + fulfilment/cancellation/amount issue → MERCHANT_DISPUTE; R-005 query → SERVICE_RESOLUTION;
R-007 denial without independent corroboration → medium-risk lead; R-006 no policy above threshold → MANUAL_REVIEW;
R-008 contradictions → confidence penalty and manual review below 0.5.

## Lower-level ChatModel use
`ChatClient` is used for orchestration. The `ChatModel` bean is injected directly where model-specific options are
needed (Ollama JSON-schema `format`) and in tests, where a `ScriptedChatModel` replaces the model so tests are
deterministic and offline.

## Facts by origin
- **User (intake):** statement, recognises merchant, card possession, claimed issue - stored as `customer-statement
  (intake)` signals and never treated as verified evidence.
- **Tools:** transaction status/authentication, risk signals, device/geo, merchant profile, prior disputes, SLA.
- **RAG:** policy chunks with chunk ID, section, version and score.

## Embeddings
`nomic-embed-text` via Ollama (768 dimensions, cosine similarity) for LLM mode; deterministic local hashing
embeddings (512 dimensions, `capstone.embedding.local-dimensions`) for the offline profile. Vector dimensions are
fixed per provider - an index built with one provider is never searched with the other.

## State machine vs the specification table
The specification's table is a minimum. This implementation adds audited transitions needed for real operation:
`INCOMPLETE -> UNDER_REVIEW` (reviewer may still adjudicate an incomplete case), `READY_FOR_REVIEW -> ENRICHING`
(re-run analysis), `UNDER_REVIEW -> INCOMPLETE/CLOSED` (reviewer request/close dispositions) and
`CLOSED -> UNDER_REVIEW` (audited reopen, mirroring RESOLVED). Every transition emits a `STATE_CHANGED` audit event;
reopens emit `CASE_REOPENED` with the reviewer identity and reason.
