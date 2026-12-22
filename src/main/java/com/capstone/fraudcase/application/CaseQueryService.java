package com.capstone.fraudcase.application;

import com.capstone.fraudcase.api.ApiExceptions;
import com.capstone.fraudcase.persistence.AuditEventEntity;
import com.capstone.fraudcase.persistence.AuditEventRepository;
import com.capstone.fraudcase.persistence.EvidenceItemEntity;
import com.capstone.fraudcase.persistence.EvidenceItemRepository;
import com.capstone.fraudcase.persistence.FraudCaseEntity;
import com.capstone.fraudcase.persistence.FraudCaseRepository;
import com.capstone.fraudcase.persistence.HumanReviewEntity;
import com.capstone.fraudcase.persistence.HumanReviewRepository;
import com.capstone.fraudcase.persistence.PolicyCitationEntity;
import com.capstone.fraudcase.persistence.PolicyCitationRepository;
import com.capstone.fraudcase.persistence.RecommendationEntity;
import com.capstone.fraudcase.persistence.RecommendationRepository;
import com.capstone.fraudcase.persistence.RetrievedChunkEntity;
import com.capstone.fraudcase.persistence.RetrievedChunkRepository;
import com.capstone.fraudcase.persistence.ToolTraceEntity;
import com.capstone.fraudcase.persistence.ToolTraceRepository;
import com.capstone.fraudcase.persistence.TransactionClaimEntity;
import com.capstone.fraudcase.persistence.TransactionClaimRepository;
import com.capstone.fraudcase.persistence.CaseChatMessageEntity;
import com.capstone.fraudcase.persistence.CaseChatMessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Read model for the case view: case, evidence, plan, traces, retrieval, recommendations, reviews and audit. */
@Service
@Transactional(readOnly = true)
public class CaseQueryService {

    public static final List<String> BLOCKED_ACTIONS = List.of("ISSUE_CREDIT_OR_REFUND", "BLOCK_OR_FREEZE_CARD",
            "TRANSFER_OR_REVERSE_FUNDS", "FILE_REGULATORY_REPORT", "CONTACT_CUSTOMER_AUTOMATICALLY");

    private final FraudCaseRepository cases;
    private final TransactionClaimRepository transactions;
    private final RecommendationRepository recommendations;
    private final PolicyCitationRepository citations;
    private final EvidenceItemRepository evidence;
    private final ToolTraceRepository traces;
    private final RetrievedChunkRepository chunks;
    private final HumanReviewRepository reviews;
    private final AuditEventRepository audit;
    private final CaseChatMessageRepository chat;

    public CaseQueryService(FraudCaseRepository cases, TransactionClaimRepository transactions,
                            RecommendationRepository recommendations, PolicyCitationRepository citations,
                            EvidenceItemRepository evidence, ToolTraceRepository traces,
                            RetrievedChunkRepository chunks, HumanReviewRepository reviews,
                            AuditEventRepository audit, CaseChatMessageRepository chat) {
        this.cases = cases;
        this.transactions = transactions;
        this.recommendations = recommendations;
        this.citations = citations;
        this.evidence = evidence;
        this.traces = traces;
        this.chunks = chunks;
        this.reviews = reviews;
        this.audit = audit;
        this.chat = chat;
    }

    public record RecommendationView(RecommendationEntity recommendation, List<PolicyCitationEntity> policyCitations) {
    }

    public record AnalysisView(RecommendationView recommendation, List<String> plan, List<ToolTraceEntity> toolTraces,
                               List<EvidenceItemEntity> evidence, List<RetrievedChunkEntity> retrievedChunks) {
    }

    public record CaseView(FraudCaseEntity fraudCase, List<TransactionClaimEntity> transactions,
                           AnalysisView latestAnalysis, List<RecommendationView> recommendationHistory,
                           List<HumanReviewEntity> reviews, List<AuditEventEntity> auditTrail,
                           List<CaseChatMessageEntity> conversation, boolean humanReviewRequired,
                           List<String> blockedAutomaticActions) {
    }

    public record CaseSummary(String caseId, String state, String channel, String customerRef, String claimedIssue,
                              String createdAt) {
    }

    public CaseView view(String caseId) {
        FraudCaseEntity c = cases.findById(caseId).orElseThrow(() -> ApiExceptions.notFound("Case " + caseId));
        List<RecommendationView> history = recommendations.findByCaseIdOrderByCreatedAtAsc(caseId).stream()
                .map(r -> new RecommendationView(r, citations.findByRecommendationId(r.getRecommendationId())))
                .toList();
        AnalysisView latest = null;
        if (!history.isEmpty()) {
            RecommendationView last = history.get(history.size() - 1);
            String runId = last.recommendation().getRunId();
            latest = new AnalysisView(last, last.recommendation().getPlanSteps(),
                    traces.findByCaseIdAndRunIdOrderByCreatedAt(caseId, runId),
                    evidence.findByCaseIdAndRunIdOrderByObservedAt(caseId, runId),
                    chunks.findByCaseIdAndRunIdOrderByScoreDesc(caseId, runId));
        }
        return new CaseView(c, transactions.findByCaseIdOrderByTransactionRef(caseId), latest, history,
                reviews.findByCaseIdOrderByReviewedAtAsc(caseId), audit.findByCaseIdOrderBySequenceNoAsc(caseId),
                chat.findByConversationIdOrderByMessageIndexAsc(caseId), true, BLOCKED_ACTIONS);
    }

    public List<CaseSummary> recent() {
        return cases.findTop50ByOrderByCreatedAtDesc().stream().map(c -> new CaseSummary(c.getCaseId(),
                c.getState().name(), c.getChannel().name(), c.getCustomerRef(), c.getClaimedIssue().name(),
                c.getCreatedAt().toString())).toList();
    }
}
