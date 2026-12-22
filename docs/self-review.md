# Self-review

1. **Why agentic, not only generative?** The system plans, calls approved tools (the model selects optional ones),
   observes structured results, retrieves policy, then produces a validated recommendation. The application, not the
   model, owns state, guardrails and persistence.
2. **Which facts come from where?** Intake facts are tagged `customer-statement (intake)`; tool facts carry the tool
   name and trace ID; policy facts carry chunk ID, section, version and score. The UI and API show all three.
3. **Unavailable dependencies.** A tool failure or timeout becomes a traced `ERROR`/`TIMEOUT`/`NOT_FOUND` and
   missing evidence (R-001 → INCOMPLETE). If the model is unavailable or invalid after 2 attempts, the result is a manual
   review fallback, and rules mode still works. An empty or failed vector store makes retrieval abstain, which
   forces manual review.
4. **Proving memory isolation.** The conversation ID is the case ID; `CaseMemoryIsolationTest` plants a fact in
   case A and asserts that it is absent from case B's prompt, memory and answer, and present in case A's follow-up.
5. **Missing or contradictory policy.** No chunk above the threshold means no citations; R-006 and G-NO-POLICY
   force manual review and state that policy evidence was not found. Contradictory evidence is listed and lowers
   confidence (R-008 and G-CONTRADICTION).
6. **Why a recommendation, not a decision?** `humanReviewRequired` is structurally always true. There are no action
   endpoints or tools, the safety flags fail startup, and the reviewer's disposition is a separate record.
7. **What Devin generated and how it was verified.** Devin generated the code, tests and documents. Each step was
   compiled and run. Tests found and fixed an ordering bug in the rules agent, where the R-006 missing-information
   entry was being overwritten. Retrieval thresholds were tuned from observed embedding scores, and the live
   Ollama runs were inspected.
8. **Hardest decision.** Keeping the model useful while making it unable to own outcomes. This was solved by
   splitting the work into a two-phase call (tool selection, then structured decision) followed by
   application-owned validation and guardrails. It was validated with the scripted-model tests for malformed
   JSON, invalid enums, fabricated citations and claimed refunds.
9. **LangChain4j.** Not implemented (optional). `FraudCaseProcessor`, the tools, the domain model and the
   validator are framework-neutral, so a `LangChain4jFraudCaseAgent` could be added without changing the service.
10. **Before a real bank environment:** approved model hosting and evaluation, real authentication and
    authorisation (per-case access control), a persistent vector store, a production database, secrets management,
    data-protection review, monitoring and alerting, model risk management sign-off, red-team testing, and
    integration only through approved, read-only adapters.

## Known limitations
- `qwen2.5:3b` on CPU takes about 1 minute per analysis, and its route can vary between runs. The rules mode and
  guardrails bound this.
- The local hashing embeddings in the offline profile are lexical, not semantic.
- The in-memory vector store is rebuilt at startup. The H2 database is file-based for the demo.
- The demo has no authentication. Reviewer identity is free text.
