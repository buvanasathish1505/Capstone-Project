package com.capstone.fraudcase.agent;

import com.capstone.fraudcase.application.AuditService;
import com.capstone.fraudcase.application.EvidenceCollector;
import com.capstone.fraudcase.application.PrivacyGuard;
import com.capstone.fraudcase.domain.CaseSnapshot;
import com.capstone.fraudcase.domain.CaseSnapshot.TransactionSnapshot;
import com.capstone.fraudcase.domain.Enums.ActorType;
import com.capstone.fraudcase.domain.Enums.InvokedBy;
import com.capstone.fraudcase.domain.EvidenceBundle;
import com.capstone.fraudcase.domain.FraudCaseContext;
import com.capstone.fraudcase.tools.ToolExecutor.ToolOutcome;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.capstone.fraudcase.tools.EvidenceTools.*;

/**
 * Model-facing tool adapter, created per analysis run. Every method is scoped to the current case (the model cannot
 * read another case's customer, transaction or merchant), bounded by a tool-call limit, and goes through the same
 * {@link EvidenceCollector} path as the orchestrator, so all calls are traced and audited. There are deliberately no
 * tools that move funds, block cards, issue credit, file reports or contact customers.
 */
public class AgentToolset {

    private final FraudCaseContext ctx;
    private final EvidenceCollector collector;
    private final AuditService audit;
    private final PrivacyGuard privacyGuard;
    private final int maxCalls;
    private final AtomicInteger calls = new AtomicInteger();

    public AgentToolset(FraudCaseContext ctx, EvidenceCollector collector, AuditService audit,
                        PrivacyGuard privacyGuard, int maxCalls) {
        this.ctx = ctx;
        this.collector = collector;
        this.audit = audit;
        this.privacyGuard = privacyGuard;
        this.maxCalls = maxCalls;
    }

    @Tool(name = GET_TRANSACTION_DETAILS, description = "Look up one disputed transaction of this case: status, "
            + "channel, authentication, timestamp, amount and masked merchant.")
    public Map<String, Object> getTransactionDetails(
            @ToolParam(description = "Transaction reference from the case, e.g. TXN-801") String transactionId) {
        if (!allowed(GET_TRANSACTION_DETAILS)) {
            return limitReached();
        }
        if (!caseTransaction(transactionId)) {
            return rejected("transactionId is not part of this case");
        }
        return view(collector.transaction(snapshot(), ctx.runId(), bundle(), InvokedBy.MODEL, transactionId));
    }

    @Tool(name = GET_CUSTOMER_RISK_SIGNALS, description = "Return account-age band and behavioural anomaly signals "
            + "for this case's masked customer.")
    public Map<String, Object> getCustomerRiskSignals() {
        if (!allowed(GET_CUSTOMER_RISK_SIGNALS)) {
            return limitReached();
        }
        return view(collector.customerRisk(snapshot(), ctx.runId(), bundle(), InvokedBy.MODEL));
    }

    @Tool(name = CHECK_DEVICE_AND_GEO_SIGNALS, description = "Compare the device and location used for a transaction "
            + "with the customer's recent known patterns.")
    public Map<String, Object> checkDeviceAndGeoSignals(
            @ToolParam(description = "Transaction reference from the case") String transactionId) {
        if (!allowed(CHECK_DEVICE_AND_GEO_SIGNALS)) {
            return limitReached();
        }
        if (!caseTransaction(transactionId)) {
            return rejected("transactionId is not part of this case");
        }
        return view(collector.deviceAndGeo(snapshot(), ctx.runId(), bundle(), InvokedBy.MODEL, transactionId));
    }

    @Tool(name = GET_MERCHANT_RISK_SIGNALS, description = "Return the training-only merchant profile: category, prior "
            + "dispute-rate band and risk flags.")
    public Map<String, Object> getMerchantRiskSignals(
            @ToolParam(description = "Merchant reference from the case, e.g. MRC-STREAM-14") String merchantRef) {
        if (!allowed(GET_MERCHANT_RISK_SIGNALS)) {
            return limitReached();
        }
        if (snapshot().transactions().stream().noneMatch(t -> t.merchant().equals(merchantRef))) {
            return rejected("merchantRef is not part of this case");
        }
        return view(collector.merchant(snapshot(), ctx.runId(), bundle(), InvokedBy.MODEL, merchantRef));
    }

    @Tool(name = GET_PRIOR_DISPUTES, description = "Summarise this customer's dispute count by lookback band and "
            + "outcomes (no raw customer data).")
    public Map<String, Object> getPriorDisputes() {
        if (!allowed(GET_PRIOR_DISPUTES)) {
            return limitReached();
        }
        return view(collector.priorDisputes(snapshot(), ctx.runId(), bundle(), InvokedBy.MODEL));
    }

    @Tool(name = RETRIEVE_POLICY_EVIDENCE, description = "Search approved synthetic policy content. Returns chunks "
            + "with chunkId, source, section, score and text; empty when nothing passes the similarity threshold.")
    public Map<String, Object> retrievePolicyEvidence(
            @ToolParam(description = "Short search query describing the procedure needed") String query) {
        if (!allowed(RETRIEVE_POLICY_EVIDENCE)) {
            return limitReached();
        }
        String safe = privacyGuard.redact(query == null ? "" : query);
        safe = safe.length() > 300 ? safe.substring(0, 300) : safe;
        return view(collector.policy(snapshot(), ctx.runId(), bundle(), InvokedBy.MODEL, List.of(safe)));
    }

    @Tool(name = SAVE_AUDIT_EVENT, description = "Record a short, factual observation about this case in the "
            + "append-only audit trail. Does not change the case.")
    public Map<String, Object> saveAuditEvent(
            @ToolParam(description = "Observation, at most 300 characters") String observation) {
        if (!allowed(SAVE_AUDIT_EVENT)) {
            return limitReached();
        }
        String text = privacyGuard.redact(observation == null ? "" : observation);
        text = text.length() > 300 ? text.substring(0, 300) : text;
        var ack = audit.append(ctx.caseId(), "MODEL_OBSERVATION", ActorType.MODEL, SAVE_AUDIT_EVENT, text, text);
        bundle().recordTool(SAVE_AUDIT_EVENT, ack.eventId());
        return Map.of("eventId", ack.eventId(), "timestamp", ack.timestamp().toString());
    }

    public int callCount() {
        return calls.get();
    }

    private boolean allowed(String tool) {
        bundle().recordModelSelectedTool(tool);
        return calls.incrementAndGet() <= maxCalls;
    }

    private boolean caseTransaction(String transactionId) {
        return snapshot().transactions().stream().map(TransactionSnapshot::transactionId)
                .anyMatch(t -> t.equals(transactionId));
    }

    private Map<String, Object> view(ToolOutcome<?> outcome) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("traceId", outcome.traceId());
        m.put("status", outcome.status().name());
        m.put("result", outcome.ok() || outcome.result() != null ? outcome.result() : outcome.summary());
        return m;
    }

    private Map<String, Object> limitReached() {
        return Map.of("status", "REJECTED", "reason", "tool-call limit of " + maxCalls
                + " reached; answer with the evidence already collected");
    }

    private static Map<String, Object> rejected(String reason) {
        return Map.of("status", "REJECTED", "reason", reason);
    }

    private CaseSnapshot snapshot() {
        return ctx.caseSnapshot();
    }

    private EvidenceBundle bundle() {
        return ctx.evidence();
    }
}
