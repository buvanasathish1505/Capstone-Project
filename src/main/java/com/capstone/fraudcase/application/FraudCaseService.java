package com.capstone.fraudcase.application;

import com.capstone.fraudcase.api.ApiExceptions;
import com.capstone.fraudcase.api.CaseRequests.CreateCaseRequest;
import com.capstone.fraudcase.api.CaseRequests.ReviewRequest;
import com.capstone.fraudcase.api.CaseRequests.TransactionRequest;
import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.domain.CaseSnapshot;
import com.capstone.fraudcase.domain.CaseSnapshot.TransactionSnapshot;
import com.capstone.fraudcase.domain.CaseState;
import com.capstone.fraudcase.domain.Enums.ActorType;
import com.capstone.fraudcase.domain.Enums.Disposition;
import com.capstone.fraudcase.domain.Enums.InvokedBy;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.domain.EvidenceBundle;
import com.capstone.fraudcase.domain.EvidenceSignal;
import com.capstone.fraudcase.domain.FraudCaseContext;
import com.capstone.fraudcase.domain.FraudCaseRecommendation;
import com.capstone.fraudcase.domain.InvestigationPlan;
import com.capstone.fraudcase.domain.PolicyChunk;
import com.capstone.fraudcase.domain.PolicyCitationView;
import com.capstone.fraudcase.domain.SlaResult;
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
import com.capstone.fraudcase.persistence.TransactionClaimEntity;
import com.capstone.fraudcase.persistence.TransactionClaimRepository;
import com.capstone.fraudcase.tools.EvidenceTools;
import com.capstone.fraudcase.tools.ToolExecutor;
import com.capstone.fraudcase.tools.ToolExecutor.Status;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.Year;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.capstone.fraudcase.tools.EvidenceTools.*;

/**
 * Coordinates intake, processor selection, evidence gathering, persistence and state transitions. The model never
 * owns state: only this service changes case state, and every change is audited.
 */
@Service
public class FraudCaseService {

    private static final Logger log = LoggerFactory.getLogger(FraudCaseService.class);
    private static final EnumSet<CaseState> ANALYZABLE = EnumSet.of(CaseState.NEW, CaseState.INCOMPLETE,
            CaseState.READY_FOR_REVIEW, CaseState.ERROR);
    private static final EnumSet<CaseState> REVIEWABLE = EnumSet.of(CaseState.READY_FOR_REVIEW, CaseState.INCOMPLETE,
            CaseState.UNDER_REVIEW, CaseState.RESOLVED, CaseState.CLOSED);

    private final FraudCaseRepository cases;
    private final TransactionClaimRepository transactions;
    private final EvidenceItemRepository evidenceItems;
    private final RecommendationRepository recommendations;
    private final PolicyCitationRepository citations;
    private final RetrievedChunkRepository retrievedChunks;
    private final HumanReviewRepository reviews;
    private final AuditService audit;
    private final PrivacyGuard privacyGuard;
    private final InvestigationPlanner planner;
    private final EvidenceCollector collector;
    private final RecommendationGuardrails guardrails;
    private final ProcessorRegistry processors;
    private final EvidenceTools tools;
    private final ToolExecutor executor;
    private final CapstoneProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Set<String> running = ConcurrentHashMap.newKeySet();

    public FraudCaseService(FraudCaseRepository cases, TransactionClaimRepository transactions,
                            EvidenceItemRepository evidenceItems, RecommendationRepository recommendations,
                            PolicyCitationRepository citations, RetrievedChunkRepository retrievedChunks,
                            HumanReviewRepository reviews, AuditService audit, PrivacyGuard privacyGuard,
                            InvestigationPlanner planner, EvidenceCollector collector,
                            RecommendationGuardrails guardrails, ProcessorRegistry processors, EvidenceTools tools,
                            ToolExecutor executor, CapstoneProperties properties, ObjectMapper objectMapper,
                            Clock clock) {
        this.cases = cases;
        this.transactions = transactions;
        this.evidenceItems = evidenceItems;
        this.recommendations = recommendations;
        this.citations = citations;
        this.retrievedChunks = retrievedChunks;
        this.reviews = reviews;
        this.audit = audit;
        this.privacyGuard = privacyGuard;
        this.planner = planner;
        this.collector = collector;
        this.guardrails = guardrails;
        this.processors = processors;
        this.tools = tools;
        this.executor = executor;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- intake

    @Transactional
    public String createCase(CreateCaseRequest req) {
        Set<String> seen = new HashSet<>();
        for (TransactionRequest t : req.transactions()) {
            if (!seen.add(t.transactionId())) {
                throw ApiExceptions.invalid("transactionId " + t.transactionId() + " is duplicated within the case");
            }
        }
        Instant now = clock.instant();
        String caseId = "CASE-" + Year.now(clock).getValue() + "-" + UUID.randomUUID().toString().substring(0, 8)
                .toUpperCase();
        String statement = privacyGuard.redact(req.statement().trim());
        String note = privacyGuard.redact(req.claim().note());
        FraudCaseEntity c = new FraudCaseEntity();
        c.setCaseId(caseId);
        c.setState(CaseState.NEW);
        c.setChannel(req.channel());
        c.setReportedAt(req.reportedAt() != null ? req.reportedAt() : now);
        c.setStatement(statement);
        c.setCustomerRef(req.customerRef());
        c.setAccountAgeBand(req.accountAgeBand());
        c.setCustomerPresent(req.customerPresent());
        c.setRecognisesMerchant(req.claim().recognisesMerchant());
        c.setCardPossession(req.claim().cardPossession());
        c.setClaimedIssue(req.claim().claimedIssue());
        c.setContactOutcome(req.claim().contactOutcome());
        c.setClaimNote(note);
        c.setConsentToInvestigate(Boolean.TRUE.equals(req.claim().consentToInvestigate()));
        c.setAttachmentsMetadata(toJson(req.attachmentsMetadata() == null ? List.of() : req.attachmentsMetadata()));
        c.setCreatedAt(now);
        c.setUpdatedAt(now);
        cases.save(c);
        for (TransactionRequest t : req.transactions()) {
            TransactionClaimEntity e = new TransactionClaimEntity();
            e.setClaimId("CLM-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
            e.setCaseId(caseId);
            e.setTransactionRef(t.transactionId());
            e.setTimestamp(t.timestamp());
            e.setAmount(t.amount());
            e.setCurrency(t.currency());
            e.setMerchant(t.merchant());
            e.setChannel(t.channel());
            e.setStatus(t.status());
            e.setIssueType(req.claim().claimedIssue());
            transactions.save(e);
        }
        audit.append(caseId, "CASE_CREATED", ActorType.HUMAN, "intake-api", "Case created via " + req.channel()
                + " with " + req.transactions().size() + " transaction(s); state NEW", toJson(req));
        if (!statement.equals(req.statement().trim()) || (note != null && !note.equals(req.claim().note()))) {
            audit.append(caseId, "PII_REDACTED_AT_INTAKE", ActorType.SYSTEM, "privacy-guard",
                    "Number/email/phone patterns redacted from free text before storage", caseId);
        }
        return caseId;
    }

    // ---------------------------------------------------------------- analysis

    public record AnalysisOutcome(String caseId, String recommendationId, boolean replayed) {
    }

    public AnalysisOutcome analyze(String caseId, ProcessorMode requestedMode, String idempotencyKey) {
        FraudCaseEntity entity = load(caseId);
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = recommendations.findFirstByCaseIdAndIdempotencyKey(caseId, idempotencyKey);
            if (existing.isPresent()) {
                return new AnalysisOutcome(caseId, existing.get().getRecommendationId(), true);
            }
        }
        if (!ANALYZABLE.contains(entity.getState())) {
            throw ApiExceptions.conflict("INVALID_STATE", "Case in state " + entity.getState()
                    + " cannot be analysed; allowed from " + ANALYZABLE);
        }
        if (!running.add(caseId)) {
            throw ApiExceptions.conflict("ANALYSIS_IN_PROGRESS", "An analysis is already running for " + caseId);
        }
        ProcessorMode mode = requestedMode != null ? requestedMode : properties.getProcessorMode();
        String runId = "RUN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        try {
            transition(caseId, CaseState.ENRICHING, "Analysis " + runId + " started in " + mode + " mode", mode);
            CaseSnapshot snapshot = snapshot(caseId);
            InvestigationPlan plan = planner.plan(snapshot);
            audit.append(caseId, "PLAN_CREATED", ActorType.AGENT, "investigation-planner", "Intent "
                    + plan.initialIntent() + "; required tools " + plan.requiredTools() + "; optional "
                    + plan.optionalTools(), toJson(plan));

            EvidenceBundle bundle = new EvidenceBundle();
            collector.recordIntakeFacts(snapshot, bundle);
            if (!bundle.injectionIndicators().isEmpty()) {
                audit.append(caseId, "PROMPT_INJECTION_SUSPECTED", ActorType.SYSTEM, "privacy-guard",
                        "Instruction-like text found in case input; treated as data only", String.join("|",
                                bundle.injectionIndicators()));
            }
            collector.collectTransactions(snapshot, runId, bundle, InvokedBy.ORCHESTRATOR);
            collector.customerRisk(snapshot, runId, bundle, InvokedBy.ORCHESTRATOR);
            if (plan.requiredTools().contains(CHECK_DEVICE_AND_GEO_SIGNALS)) {
                collector.deviceAndGeo(snapshot, runId, bundle, InvokedBy.ORCHESTRATOR, null);
            }
            if (mode == ProcessorMode.RULES) {
                runOptionalTools(snapshot, runId, bundle, plan);
            }
            var policyOutcome = collector.policy(snapshot, runId, bundle, InvokedBy.ORCHESTRATOR,
                    planner.policyQueries(planner.initialIntent(snapshot)));
            var retrieval = policyOutcome.result() != null ? policyOutcome.result()
                    : new FraudCaseContext.RetrievalResult(plan.policyQuery(), List.of(),
                    properties.getRetrieval().getSimilarityThreshold(), properties.getRetrieval().getTopK(), false,
                    policyOutcome.summary());
            FraudCaseContext ctx = new FraudCaseContext(caseId, runId, snapshot, plan, bundle, retrieval);

            FraudCaseRecommendation rec = processors.get(mode).analyze(ctx);
            rec = guardrails.enforce(rec, ctx);
            SlaResult sla = calculateSla(snapshot, runId, bundle, rec);
            rec = rec.toBuilder().toolTraceIds(bundle.toolTraceIds()).build();

            String recommendationId = persist(ctx, rec, sla, idempotencyKey);
            boolean incomplete = !bundle.missingRequiredEvidence().isEmpty();
            transition(caseId, incomplete ? CaseState.INCOMPLETE : CaseState.READY_FOR_REVIEW,
                    "Recommendation " + recommendationId + " saved: " + rec.classification() + " -> "
                            + rec.recommendedRoute() + " (human review required)", mode);
            return new AnalysisOutcome(caseId, recommendationId, false);
        } catch (RuntimeException e) {
            log.error("Analysis {} failed for {}", runId, caseId, e);
            try {
                transition(caseId, CaseState.ERROR, "Analysis " + runId + " failed: " + e.getClass().getSimpleName(),
                        mode);
            } catch (RuntimeException inner) {
                log.warn("Could not move {} to ERROR: {}", caseId, inner.toString());
            }
            throw new ApiExceptions.ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ANALYSIS_FAILED",
                    "Analysis failed safely; case moved to ERROR and can be retried");
        } finally {
            running.remove(caseId);
        }
    }

    private void runOptionalTools(CaseSnapshot snapshot, String runId, EvidenceBundle bundle, InvestigationPlan plan) {
        for (String tool : plan.optionalTools()) {
            switch (tool) {
                case GET_MERCHANT_RISK_SIGNALS -> collector.merchants(snapshot, runId, bundle, InvokedBy.ORCHESTRATOR);
                case GET_PRIOR_DISPUTES -> collector.priorDisputes(snapshot, runId, bundle, InvokedBy.ORCHESTRATOR);
                case CHECK_DEVICE_AND_GEO_SIGNALS ->
                        collector.deviceAndGeo(snapshot, runId, bundle, InvokedBy.ORCHESTRATOR, null);
                default -> {
                }
            }
        }
    }

    private SlaResult calculateSla(CaseSnapshot c, String runId, EvidenceBundle bundle, FraudCaseRecommendation rec) {
        var outcome = executor.execute(c.caseId(), runId, CALCULATE_CASE_SLA, InvokedBy.ORCHESTRATOR,
                "route=" + rec.recommendedRoute() + ",risk=" + rec.riskLevel(),
                () -> tools.calculateCaseSla(rec.recommendedRoute(), rec.riskLevel(), c.reportedAt()),
                r -> Status.SUCCESS, r -> r.queue() + " target " + r.targetAt() + " (" + r.targetHours() + "h)");
        bundle.recordTool(CALCULATE_CASE_SLA, outcome.traceId());
        return outcome.result();
    }

    private String persist(FraudCaseContext ctx, FraudCaseRecommendation rec, SlaResult sla,
                             String idempotencyKey) {
        Instant now = clock.instant();
        String caseId = ctx.caseId();
        for (EvidenceSignal s : ctx.evidence().signals()) {
            evidenceItems.save(new EvidenceItemEntity(newId("EV"), caseId, ctx.runId(), s.type(),
                    CaseFormatter.truncate(s.value(), 480), s.severity(), s.source(), s.traceId(), now));
        }
        for (PolicyChunk c : ctx.evidence().retrievedChunks()) {
            retrievedChunks.save(new RetrievedChunkEntity(newId("RC"), caseId, ctx.runId(),
                    CaseFormatter.truncate(ctx.policy().query(), 900), c.chunkId(), c.documentId(), c.version(),
                    c.source(), c.section(), c.sectionTitle(), c.score(), CaseFormatter.truncate(c.text(), 1900),
                    ctx.evidence().retrievedBy(c.chunkId()), now));
        }
        RecommendationEntity r = new RecommendationEntity();
        String recommendationId = newId("REC");
        r.setRecommendationId(recommendationId);
        r.setCaseId(caseId);
        r.setRunId(ctx.runId());
        r.setMode(rec.mode());
        r.setClassification(rec.classification());
        r.setRoute(rec.recommendedRoute());
        r.setRisk(rec.riskLevel());
        r.setConfidence(rec.confidence());
        r.setHumanReviewRequired(rec.humanReviewRequired());
        r.setRationale(CaseFormatter.truncate(rec.rationale(), 1990));
        r.setEvidenceSummary(rec.evidenceSummary());
        r.setMissingInformation(rec.missingInformation());
        r.setContradictions(rec.contradictions());
        r.setRulesFired(rec.rulesFired());
        r.setRuleInputFacts(rec.ruleInputFacts());
        r.setToolTraceIds(rec.toolTraceIds());
        r.setGuardrailsApplied(rec.guardrailsApplied());
        r.setPlanSteps(ctx.plan().steps());
        r.setSchemaValid(rec.schemaValid());
        r.setValidationErrors(rec.validationErrors());
        r.setFallbackUsed(rec.fallbackUsed());
        r.setModelName(rec.modelName());
        r.setPromptVersion(rec.promptVersion());
        r.setConfigVersion(configVersion());
        r.setIdempotencyKey(idempotencyKey == null || idempotencyKey.isBlank() ? null
                : CaseFormatter.truncate(idempotencyKey, 80));
        if (sla != null) {
            r.setSlaQueue(sla.queue());
            r.setSlaTargetAt(sla.targetAt());
            r.setSlaExplanation(CaseFormatter.truncate(sla.explanation(), 490));
        }
        r.setCreatedAt(now);
        recommendations.save(r);
        for (PolicyCitationView c : rec.policyCitations()) {
            citations.save(new PolicyCitationEntity(newId("CIT"), recommendationId, c.source(), c.section(),
                    c.chunkId(), c.documentId(), c.version(), c.score()));
        }
        audit.append(caseId, "RECOMMENDATION_CREATED", rec.mode() == ProcessorMode.LLM ? ActorType.MODEL
                        : ActorType.AGENT, rec.modelName(), rec.mode() + " " + rec.classification() + " -> "
                        + rec.recommendedRoute() + " risk " + rec.riskLevel() + " confidence " + rec.confidence()
                        + (rec.fallbackUsed() ? " (fallback)" : "") + "; citations " + rec.policyCitations().stream()
                        .map(PolicyCitationView::chunkId).toList(), toJson(rec));
        return recommendationId;
    }

    // ---------------------------------------------------------------- review

    public record ReviewOutcome(String reviewId, CaseState state, Route recommendedRoute, Route finalRoute) {
    }

    @Transactional
    public ReviewOutcome review(String caseId, ReviewRequest req) {
        FraudCaseEntity entity = load(caseId);
        if (!REVIEWABLE.contains(entity.getState())) {
            throw ApiExceptions.conflict("INVALID_STATE", "Case in state " + entity.getState()
                    + " cannot be reviewed; run an analysis first");
        }
        RecommendationEntity rec = recommendations.findFirstByCaseIdOrderByCreatedAtDesc(caseId)
                .orElseThrow(() -> ApiExceptions.conflict("NO_RECOMMENDATION", "Analyse the case before review"));
        Route finalRoute = switch (req.disposition()) {
            case ACCEPT_RECOMMENDATION -> rec.getRoute();
            case OVERRIDE_ROUTE -> {
                if (req.finalRoute() == null) {
                    throw ApiExceptions.invalid("finalRoute is required for OVERRIDE_ROUTE");
                }
                yield req.finalRoute();
            }
            case REQUEST_MORE_INFORMATION -> null;
            case CLOSE_INSUFFICIENT_EVIDENCE -> Route.MANUAL_REVIEW;
        };
        CaseState target = switch (req.disposition()) {
            case ACCEPT_RECOMMENDATION, OVERRIDE_ROUTE -> CaseState.RESOLVED;
            case REQUEST_MORE_INFORMATION -> CaseState.INCOMPLETE;
            case CLOSE_INSUFFICIENT_EVIDENCE -> CaseState.CLOSED;
        };
        if (entity.getState() == CaseState.RESOLVED || entity.getState() == CaseState.CLOSED) {
            audit.append(caseId, "CASE_REOPENED", ActorType.HUMAN, req.reviewer(), "Case reopened for review by "
                    + req.reviewer(), req.reason());
        }
        if (entity.getState() != CaseState.UNDER_REVIEW) {
            transition(caseId, CaseState.UNDER_REVIEW, "Review started by " + req.reviewer(), null);
        }
        String reviewId = newId("REV");
        reviews.save(new HumanReviewEntity(reviewId, caseId, rec.getRecommendationId(), req.reviewer(),
                req.disposition(), rec.getRoute(), finalRoute, privacyGuard.redact(req.reason()),
                privacyGuard.redact(req.notes()), clock.instant()));
        audit.append(caseId, "HUMAN_REVIEW_RECORDED", ActorType.HUMAN, req.reviewer(), req.disposition()
                + ": recommended " + rec.getRoute() + " -> final " + finalRoute + " (original recommendation "
                + rec.getRecommendationId() + " preserved; no automated action executed)", toJson(req));
        transition(caseId, target, "Disposition " + req.disposition() + " by " + req.reviewer(), null);
        return new ReviewOutcome(reviewId, target, rec.getRoute(), finalRoute);
    }

    // ---------------------------------------------------------------- helpers

    public CaseSnapshot snapshot(String caseId) {
        FraudCaseEntity c = load(caseId);
        List<TransactionSnapshot> txns = transactions.findByCaseIdOrderByTransactionRef(caseId).stream()
                .map(t -> new TransactionSnapshot(t.getTransactionRef(), t.getTimestamp(), t.getAmount(),
                        t.getCurrency(), t.getMerchant(), t.getChannel(), t.getStatus())).toList();
        int attachments = 0;
        try {
            attachments = objectMapper.readTree(c.getAttachmentsMetadata() == null ? "[]"
                    : c.getAttachmentsMetadata()).size();
        } catch (JsonProcessingException ignored) {
            // metadata is informational only
        }
        return new CaseSnapshot(c.getCaseId(), c.getState(), c.getChannel(), c.getReportedAt(), c.getStatement(),
                c.getCustomerRef(), c.getAccountAgeBand(), c.getCustomerPresent(), c.getRecognisesMerchant(),
                c.getCardPossession(), c.getClaimedIssue(), c.getContactOutcome(), c.getClaimNote(),
                c.isConsentToInvestigate(), attachments, txns);
    }

    /** Analyses do not survive a restart; cases left in ENRICHING are marked ERROR so they can be re-run. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void recoverInterruptedAnalyses() {
        for (FraudCaseEntity c : cases.findByState(CaseState.ENRICHING)) {
            transition(c.getCaseId(), CaseState.ERROR, "analysis interrupted by application restart; re-run "
                    + "analysis", null);
        }
    }

    public FraudCaseEntity load(String caseId) {
        return cases.findById(caseId).orElseThrow(() -> ApiExceptions.notFound("Case " + caseId));
    }

    private void transition(String caseId, CaseState target, String reason, ProcessorMode mode) {
        FraudCaseEntity c = load(caseId);
        CaseState from = c.getState();
        if (!from.canTransitionTo(target)) {
            throw ApiExceptions.conflict("INVALID_TRANSITION", "Transition " + from + " -> " + target
                    + " is not allowed");
        }
        c.setState(target);
        c.setUpdatedAt(clock.instant());
        if (mode != null) {
            c.setLastProcessorMode(mode);
        }
        cases.save(c);
        audit.append(caseId, "STATE_CHANGED", ActorType.SYSTEM, "fraud-case-service", from + " -> " + target + ": "
                + reason, from + "->" + target);
    }

    public String configVersion() {
        var p = properties;
        return CaseFormatter.truncate("seed=" + p.getTools().getDeterministicSeed() + ";topK="
                + p.getRetrieval().getTopK() + ";threshold=" + p.getRetrieval().getSimilarityThreshold()
                + ";prompt=" + p.getLlm().getPromptVersion() + ";rules=" + p.getRules().getHighSeverityMinSignals()
                + "/" + p.getRules().getHighSeverityMinDistinctSources(), 80);
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            return String.valueOf(o);
        }
    }

    private static String newId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
    }
}
