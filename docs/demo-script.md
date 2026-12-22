# Demonstration script (about 10 minutes)

1. **Problem and boundary** - dispute triage for bank operations; advisory only; human review on every
   recommendation; blocked actions listed in the UI.
2. **Repository** - show `AGENTS.md`, package layout, `application.yml` (`capstone.processor-mode`, retrieval,
   safety flags) and `FraudCaseProcessor`.
3. **Create the sample case** - UI → "T01 unrecognised card-not-present" → *Create case* (state `NEW`, masked IDs).
4. **LLM analysis** - choose *LLM-assisted*, *Run analysis* (about 1 minute on CPU). Show the plan, tool calls
   (`ORCHESTRATOR` vs `MODEL`), request hashes and deterministic results.
5. **RAG** - show the retrieved chunks with scores and the citations (`cdp-032` and others) in the recommendation.
   Use the *Policy search* box: "duplicate transaction fingerprint" (hits) vs "chocolate cake recipe" (abstains).
6. **Case memory** - ask "Which evidence is still missing?" then open another case and ask the same question; the
   answer stays within that case.
7. **Rules mode** - rerun analysis with *Deterministic rules* and compare: rule IDs and input facts.
8. **Failure / abstention** - create T04 (`TXN-404`): INSUFFICIENT_EVIDENCE, state `INCOMPLETE`, no fabricated
   details. Optionally T10: prompt injection is flagged and ignored.
9. **Human review** - override the route with a reason; show the original recommendation unchanged, the review
   record and the hash-chained audit trail (`/api/audit/verify`).
10. **Limitations** - small local model latency and variance, synthetic data, in-memory vector store; optional
    LangChain4j/Chroma not implemented by design.
