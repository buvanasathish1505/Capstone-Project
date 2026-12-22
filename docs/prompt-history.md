# Prompt and issue log

| # | Prompt to Devin (summary) | Result | Human verification |
|---|---------------------------|--------|--------------------|
| 1 | Provide the capstone brief in parts; implement the Spring AI baseline only, address out-of-scope items, run the app, produce a PPT | Plan agreed: Spring Boot 3.5 + Spring AI 1.1, local Ollama, no LangChain4j/Chroma | Plan reviewed against sections 3-14 |
| 2 | Bootstrap and domain | `pom.xml`, enums, case state machine, validated DTOs | `mvn compile` |
| 3 | Persistence | Flyway `V1__init.sql`, JPA entities, append-only repositories, hash-chained `AuditService` | Startup with Flyway validate; `auditChain` health |
| 4 | Tools | 8 tools, fixtures + SHA-256 derivation, `ToolExecutor` timeout/trace/audit | `EvidenceToolsTest` (T11) |
| 5 | Processors | `RulesFraudCaseAgent` R-001..R-008, `ProcessorRegistry` | `ScenarioRulesTest`; fixed rule-input-facts ordering bug found by T05 |
| 6 | Spring AI agent | Prompt templates, `@Tool` toolset, `BeanOutputConverter`, validator, repair, fallback | `LlmAgentTest` with scripted model; live run on Ollama |
| 7 | RAG | Synthetic policy pack, parser, `SimpleVectorStore`, thresholds, quarantine | `KnowledgeRetrievalTest`; threshold tuned from observed nomic scores (0.83 relevant vs 0.41 off-topic) |
| 8 | Memory | JPA `ChatMemoryRepository`, window memory, retention | `CaseMemoryIsolationTest` (T08) |
| 9 | Review | Separate human review, state transitions, UI | `HumanReviewTest` (T12), `ApiAndSafetyTest` |

## Prompt templates (versioned: `fraud-triage-v1`)
- `prompts/system.st` - role, grounding, untrusted-data, citation, human-review and no-action rules.
- `prompts/investigate.st` - act/observe turn with optional tool list.
- `prompts/decide.st` - case summary, tool evidence, policy context, conversation context, guardrails, schema.
- `prompts/repair.st` - validation errors and schema for the bounded retry.
- `prompts/chat-system.st` - case-scoped follow-up chat.
