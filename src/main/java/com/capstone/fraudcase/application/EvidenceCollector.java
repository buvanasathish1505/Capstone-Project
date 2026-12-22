package com.capstone.fraudcase.application;

import com.capstone.fraudcase.domain.CaseSnapshot;
import com.capstone.fraudcase.domain.CaseSnapshot.TransactionSnapshot;
import com.capstone.fraudcase.domain.EvidenceBundle;
import com.capstone.fraudcase.domain.EvidenceSignal;
import com.capstone.fraudcase.domain.Enums.ClaimedIssue;
import com.capstone.fraudcase.domain.Enums.InvokedBy;
import com.capstone.fraudcase.domain.Enums.Severity;
import com.capstone.fraudcase.domain.Enums.TransactionChannel;
import com.capstone.fraudcase.domain.FraudCaseContext.RetrievalResult;
import com.capstone.fraudcase.knowledge.PolicyKnowledgeService;
import com.capstone.fraudcase.tools.EvidenceTools;
import com.capstone.fraudcase.tools.ToolExecutor;
import com.capstone.fraudcase.tools.ToolExecutor.Status;
import com.capstone.fraudcase.tools.ToolExecutor.ToolOutcome;
import com.capstone.fraudcase.tools.ToolResults.CustomerRiskSignals;
import com.capstone.fraudcase.tools.ToolResults.DeviceGeoSignals;
import com.capstone.fraudcase.tools.ToolResults.MerchantRiskSignals;
import com.capstone.fraudcase.tools.ToolResults.PriorDisputes;
import com.capstone.fraudcase.tools.ToolResults.TransactionDetails;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.capstone.fraudcase.tools.EvidenceTools.*;

/**
 * Calls approved tools through the {@link ToolExecutor} (timeout, trace, audit) and converts their structured results
 * into provenance-tagged evidence signals. Used by both the orchestrator and the model-facing tool adapter, so the
 * evidence a model sees is identical to what is persisted.
 */
@Component
public class EvidenceCollector {

    public static final String INTAKE_SOURCE = "customer-statement (intake)";
    static final int GEO_ANOMALY_KM = 1000;
    static final int TRUSTED_DEVICE_DAYS = 180;

    private final EvidenceTools tools;
    private final ToolExecutor executor;
    private final PolicyKnowledgeService knowledge;
    private final PrivacyGuard privacyGuard;

    public EvidenceCollector(EvidenceTools tools, ToolExecutor executor, PolicyKnowledgeService knowledge,
                             PrivacyGuard privacyGuard) {
        this.tools = tools;
        this.executor = executor;
        this.knowledge = knowledge;
        this.privacyGuard = privacyGuard;
    }

    /** Facts supplied by the customer at intake; recorded separately from tool evidence. */
    public void recordIntakeFacts(CaseSnapshot c, EvidenceBundle bundle) {
        if (!c.consentToInvestigate()) {
            bundle.addMissingRequiredEvidence("customer consent to investigate");
        }
        if (Boolean.FALSE.equals(c.recognisesMerchant())) {
            bundle.addSignal(new EvidenceSignal("CUSTOMER_DENIES_MERCHANT", "Customer does not recognise the merchant",
                    Severity.MEDIUM, INTAKE_SOURCE, null));
        } else if (Boolean.TRUE.equals(c.recognisesMerchant())) {
            bundle.addSignal(new EvidenceSignal("CUSTOMER_RECOGNISES_MERCHANT", "Customer recognises the merchant",
                    Severity.LOW, INTAKE_SOURCE, null));
        }
        if (Boolean.TRUE.equals(c.cardPossession())) {
            bundle.addSignal(new EvidenceSignal("CARD_IN_POSSESSION", "Customer still holds the card", Severity.LOW,
                    INTAKE_SOURCE, null));
        }
        if (c.claimedIssue() != null) {
            bundle.addSignal(new EvidenceSignal("CLAIMED_ISSUE", c.claimedIssue().name(), Severity.LOW, INTAKE_SOURCE,
                    null));
        }
        for (String indicator : privacyGuard.injectionIndicators(c.statement() + "\n" + nullToEmpty(c.claimNote()))) {
            bundle.addInjectionIndicator(indicator);
        }
    }

    public List<ToolOutcome<TransactionDetails>> collectTransactions(CaseSnapshot c, String runId, EvidenceBundle b,
                                                                     InvokedBy by) {
        List<ToolOutcome<TransactionDetails>> outcomes = new ArrayList<>();
        for (TransactionSnapshot t : c.transactions()) {
            outcomes.add(transaction(c, runId, b, by, t.transactionId()));
        }
        detectDuplicates(c, b);
        return outcomes;
    }

    public ToolOutcome<TransactionDetails> transaction(CaseSnapshot c, String runId, EvidenceBundle b, InvokedBy by,
                                                       String transactionId) {
        var outcome = executor.execute(c.caseId(), runId, GET_TRANSACTION_DETAILS, by, "transactionId=" + transactionId,
                () -> tools.getTransactionDetails(c.caseId(), transactionId),
                r -> r.found() ? Status.SUCCESS : Status.NOT_FOUND,
                r -> r.found() ? r.transactionId() + " " + r.status() + " " + r.channel() + " " + r.amount() + " "
                        + r.currency() + " auth=" + r.authentication() + " fp=" + r.fingerprint()
                        : r.transactionId() + " not found");
        b.recordTool(GET_TRANSACTION_DETAILS, outcome.traceId());
        String trace = outcome.traceId();
        if (!outcome.ok()) {
            b.addMissingRequiredEvidence("transaction record for " + transactionId);
            b.addSignal(new EvidenceSignal("TRANSACTION_LOOKUP_FAILED", transactionId + ": " + outcome.status(),
                    Severity.HIGH, GET_TRANSACTION_DETAILS, trace));
            return outcome;
        }
        TransactionDetails d = outcome.result();
        b.recordFingerprint(d.transactionId(), d.fingerprint());
        b.addSignal(new EvidenceSignal("TRANSACTION_FOUND", d.transactionId() + " " + d.status() + " " + d.channel()
                + " " + d.amount() + " " + d.currency() + " at " + d.maskedMerchant(), Severity.LOW,
                GET_TRANSACTION_DETAILS, trace));
        boolean cnp = EnumSet.of(TransactionChannel.ECOMMERCE, TransactionChannel.MOTO, TransactionChannel.RECURRING)
                .contains(TransactionChannel.valueOf(d.channel()));
        if ("NOT_AVAILABLE".equals(d.authentication())) {
            b.addMissingInformation("authentication challenge outcome for " + d.transactionId());
        } else if (cnp && "THREE_DS_NOT_ATTEMPTED".equals(d.authentication())) {
            b.addSignal(new EvidenceSignal("CNP_WITHOUT_STRONG_AUTH", d.transactionId()
                    + ": card-not-present without 3-D Secure", Severity.MEDIUM, GET_TRANSACTION_DETAILS, trace));
        } else {
            b.addSignal(new EvidenceSignal("AUTHENTICATION_METHOD", d.transactionId() + ": " + d.authentication(),
                    Severity.LOW, GET_TRANSACTION_DETAILS, trace));
        }
        if (Boolean.TRUE.equals(c.cardPossession()) && Boolean.FALSE.equals(c.recognisesMerchant())
                && "CHIP_AND_PIN".equals(d.authentication())) {
            b.addContradiction(d.transactionId() + ": chip-and-PIN authentication while the customer holds the card "
                    + "and denies the transaction");
        }
        return outcome;
    }

    public ToolOutcome<CustomerRiskSignals> customerRisk(CaseSnapshot c, String runId, EvidenceBundle b, InvokedBy by) {
        var outcome = executor.execute(c.caseId(), runId, GET_CUSTOMER_RISK_SIGNALS, by,
                "customerRef=" + c.customerRef(), () -> tools.getCustomerRiskSignals(c.customerRef()),
                r -> Status.SUCCESS, r -> r.accountAgeBand() + " signals=" + r.signals().stream()
                        .map(s -> s.code() + ":" + s.severity()).toList());
        b.recordTool(GET_CUSTOMER_RISK_SIGNALS, outcome.traceId());
        if (!outcome.ok()) {
            b.addMissingInformation("customer behavioural risk signals (" + outcome.status() + ")");
            return outcome;
        }
        if (outcome.result().signals().isEmpty()) {
            b.addSignal(new EvidenceSignal("CUSTOMER_RISK_NO_ANOMALY", "No configured behavioural anomaly",
                    Severity.LOW, GET_CUSTOMER_RISK_SIGNALS, outcome.traceId()));
        }
        outcome.result().signals().forEach(s -> b.addSignal(new EvidenceSignal(s.code(), "Customer behaviour: "
                + s.code(), s.severity(), GET_CUSTOMER_RISK_SIGNALS, outcome.traceId())));
        return outcome;
    }

    public ToolOutcome<DeviceGeoSignals> deviceAndGeo(CaseSnapshot c, String runId, EvidenceBundle b, InvokedBy by,
                                                      String transactionId) {
        String txn = transactionId != null ? transactionId : c.transactions().get(0).transactionId();
        var outcome = executor.execute(c.caseId(), runId, CHECK_DEVICE_AND_GEO_SIGNALS, by,
                "customerRef=" + c.customerRef() + ",transactionId=" + txn,
                () -> tools.checkDeviceAndGeoSignals(c.customerRef(), txn), r -> Status.SUCCESS,
                r -> "newDevice=" + r.newDevice() + " deviceAgeDays=" + r.knownDeviceAgeDays() + " distanceKm="
                        + r.geoDistanceKm() + " impossibleTravel=" + r.impossibleTravel() + " confidence="
                        + r.confidence());
        b.recordTool(CHECK_DEVICE_AND_GEO_SIGNALS, outcome.traceId());
        if (!outcome.ok()) {
            b.addMissingInformation("device and location comparison (" + outcome.status() + ")");
            return outcome;
        }
        DeviceGeoSignals d = outcome.result();
        String trace = outcome.traceId();
        if (d.newDevice()) {
            b.addSignal(new EvidenceSignal("NEW_DEVICE", "Transaction from a device not seen before", Severity.HIGH,
                    CHECK_DEVICE_AND_GEO_SIGNALS, trace));
        } else {
            b.addSignal(new EvidenceSignal(d.knownDeviceAgeDays() >= TRUSTED_DEVICE_DAYS ? "TRUSTED_DEVICE"
                    : "KNOWN_DEVICE", "Device known for " + d.knownDeviceAgeDays() + " days", Severity.LOW,
                    CHECK_DEVICE_AND_GEO_SIGNALS, trace));
        }
        boolean geoAnomaly = d.impossibleTravel() || d.geoDistanceKm() > GEO_ANOMALY_KM;
        if (geoAnomaly) {
            b.addSignal(new EvidenceSignal("GEO_ANOMALY", d.geoDistanceKm() + " km from recent activity"
                    + (d.impossibleTravel() ? " (impossible travel)" : ""), Severity.HIGH,
                    CHECK_DEVICE_AND_GEO_SIGNALS, trace));
        } else {
            b.addSignal(new EvidenceSignal("GEO_CONSISTENT", d.geoDistanceKm() + " km from recent activity",
                    Severity.LOW, CHECK_DEVICE_AND_GEO_SIGNALS, trace));
        }
        if (!d.newDevice() && d.knownDeviceAgeDays() >= TRUSTED_DEVICE_DAYS && geoAnomaly) {
            b.addContradiction("Long-standing trusted device (" + d.knownDeviceAgeDays() + " days) used from a "
                    + "location " + d.geoDistanceKm() + " km away (impossible travel)");
        }
        if (d.confidence() < 0.7) {
            b.addMissingInformation("higher-confidence device/location data (tool confidence " + d.confidence() + ")");
        }
        return outcome;
    }

    public List<ToolOutcome<MerchantRiskSignals>> merchants(CaseSnapshot c, String runId, EvidenceBundle b,
                                                            InvokedBy by) {
        return c.transactions().stream().map(TransactionSnapshot::merchant).distinct()
                .map(m -> merchant(c, runId, b, by, m)).toList();
    }

    public ToolOutcome<MerchantRiskSignals> merchant(CaseSnapshot c, String runId, EvidenceBundle b, InvokedBy by,
                                                     String merchantRef) {
        var outcome = executor.execute(c.caseId(), runId, GET_MERCHANT_RISK_SIGNALS, by, "merchantRef=" + merchantRef,
                () -> tools.getMerchantRiskSignals(merchantRef), r -> Status.SUCCESS,
                r -> r.category() + " disputeRate=" + r.disputeRateBand() + " flags=" + r.riskFlags());
        b.recordTool(GET_MERCHANT_RISK_SIGNALS, outcome.traceId());
        if (!outcome.ok()) {
            b.addMissingInformation("merchant risk profile for " + merchantRef + " (" + outcome.status() + ")");
            return outcome;
        }
        MerchantRiskSignals m = outcome.result();
        b.addSignal(new EvidenceSignal("MERCHANT_PROFILE", merchantRef + " " + m.category() + ", dispute-rate band "
                + m.disputeRateBand(), "HIGH".equals(m.disputeRateBand()) ? Severity.MEDIUM : Severity.LOW,
                GET_MERCHANT_RISK_SIGNALS, outcome.traceId()));
        m.riskFlags().forEach(f -> b.addSignal(new EvidenceSignal("MERCHANT_FLAG_" + f, merchantRef + ": " + f,
                Severity.MEDIUM, GET_MERCHANT_RISK_SIGNALS, outcome.traceId())));
        return outcome;
    }

    public ToolOutcome<PriorDisputes> priorDisputes(CaseSnapshot c, String runId, EvidenceBundle b, InvokedBy by) {
        var outcome = executor.execute(c.caseId(), runId, GET_PRIOR_DISPUTES, by, "customerRef=" + c.customerRef(),
                () -> tools.getPriorDisputes(c.customerRef()), r -> Status.SUCCESS,
                r -> "last90Days=" + r.last90Days() + " last365Days=" + r.last365Days() + " outcomes=" + r.outcomes());
        b.recordTool(GET_PRIOR_DISPUTES, outcome.traceId());
        if (!outcome.ok()) {
            b.addMissingInformation("prior dispute history (" + outcome.status() + ")");
            return outcome;
        }
        PriorDisputes p = outcome.result();
        b.addSignal(new EvidenceSignal(p.last90Days() >= 2 ? "FREQUENT_PRIOR_DISPUTES" : "PRIOR_DISPUTE_HISTORY",
                p.last90Days() + " in 90 days, " + p.last365Days() + " in 365 days", p.last90Days() >= 2
                ? Severity.MEDIUM : Severity.LOW, GET_PRIOR_DISPUTES, outcome.traceId()));
        return outcome;
    }

    public ToolOutcome<RetrievalResult> policy(CaseSnapshot c, String runId, EvidenceBundle b, InvokedBy by,
                                               List<String> queries) {
        var outcome = executor.execute(c.caseId(), runId, RETRIEVE_POLICY_EVIDENCE, by,
                "queries=" + queries, () -> knowledge.searchAll(queries),
                r -> !r.available() ? Status.ERROR : r.chunks().isEmpty() ? Status.NOT_FOUND : Status.SUCCESS,
                r -> r.available() ? r.chunks().size() + " chunks >= " + r.threshold() + ": " + r.chunks().stream()
                        .map(ch -> ch.chunkId() + "(" + ch.score() + ")").toList() : r.unavailableReason());
        b.recordTool(RETRIEVE_POLICY_EVIDENCE, outcome.traceId());
        if (outcome.result() != null) {
            b.addRetrievedChunks(outcome.result().chunks(), by.name());
        }
        return outcome;
    }

    /** Flags transactions in the case that share the same fingerprint (merchant, amount, currency, time window). */
    void detectDuplicates(CaseSnapshot c, EvidenceBundle b) {
        Map<String, List<String>> byFingerprint = new LinkedHashMap<>();
        b.fingerprints().forEach((txn, fp) -> byFingerprint.computeIfAbsent(fp, k -> new ArrayList<>()).add(txn));
        byFingerprint.forEach((fp, txns) -> {
            if (txns.size() > 1) {
                List<String> sorted = txns.stream().sorted().toList();
                b.addDuplicateFingerprint(fp);
                b.addSignal(new EvidenceSignal("DUPLICATE_FINGERPRINT", String.join(" and ", sorted)
                        + " share merchant, amount and 10-minute window (fingerprint " + fp + ")", Severity.HIGH,
                        GET_TRANSACTION_DETAILS, null));
            }
        });
        if (c.claimedIssue() == ClaimedIssue.DUPLICATE_CHARGE && b.duplicateFingerprints().isEmpty()) {
            b.addMissingInformation("a second matching transaction supporting the duplicate-charge claim");
        }
        if (Boolean.TRUE.equals(c.recognisesMerchant()) && c.claimedIssue() == ClaimedIssue.UNAUTHORISED
                && b.duplicateFingerprints().isEmpty()) {
            b.addContradiction("Customer recognises the merchant but reports the transaction as unauthorised");
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
