package com.capstone.fraudcase.domain;

import java.util.List;

/**
 * Framework-neutral input to every {@code FraudCaseProcessor}. Evidence and policy are gathered
 * deterministically by the orchestrator before interpretation.
 */
public record FraudCaseContext(
        String caseId,
        String runId,
        CaseSnapshot caseSnapshot,
        InvestigationPlan plan,
        EvidenceBundle evidence,
        RetrievalResult policy) {

    public record RetrievalResult(String query, List<PolicyChunk> chunks, double threshold, int topK,
                                  boolean available, String unavailableReason) {
        public boolean hasRelevantContext() {
            return available && !chunks.isEmpty();
        }
    }
}
