package com.capstone.fraudcase.tools;

import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.domain.Enums.RiskLevel;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.domain.Enums.Severity;
import com.capstone.fraudcase.domain.Hashing;
import com.capstone.fraudcase.domain.SlaResult;
import com.capstone.fraudcase.persistence.TransactionClaimEntity;
import com.capstone.fraudcase.persistence.TransactionClaimRepository;
import com.capstone.fraudcase.tools.ToolResults.CustomerRiskSignals;
import com.capstone.fraudcase.tools.ToolResults.DeviceGeoSignals;
import com.capstone.fraudcase.tools.ToolResults.MerchantRiskSignals;
import com.capstone.fraudcase.tools.ToolResults.PriorDisputes;
import com.capstone.fraudcase.tools.ToolResults.RiskSignal;
import com.capstone.fraudcase.tools.ToolResults.TransactionDetails;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.capstone.fraudcase.tools.ToolResults.PROVENANCE;

/**
 * Deterministic implementations of the approved evidence tools. These are mocks of core-banking, device, merchant and
 * dispute systems: no real system is contacted and no real customer data is used. Lookups are scoped to the case so
 * a tool cannot read another case's transactions.
 */
@Component
public class EvidenceTools {

    public static final String GET_TRANSACTION_DETAILS = "getTransactionDetails";
    public static final String GET_CUSTOMER_RISK_SIGNALS = "getCustomerRiskSignals";
    public static final String CHECK_DEVICE_AND_GEO_SIGNALS = "checkDeviceAndGeoSignals";
    public static final String GET_MERCHANT_RISK_SIGNALS = "getMerchantRiskSignals";
    public static final String GET_PRIOR_DISPUTES = "getPriorDisputes";
    public static final String CALCULATE_CASE_SLA = "calculateCaseSla";
    public static final String RETRIEVE_POLICY_EVIDENCE = "retrievePolicyEvidence";
    public static final String SAVE_AUDIT_EVENT = "saveAuditEvent";

    private static final Pattern MASKED_REF = Pattern.compile("^[A-Z]{3,4}-[A-Z0-9-]{2,24}$");

    private final SyntheticDataSource data;
    private final TransactionClaimRepository transactions;
    private final CapstoneProperties properties;

    public EvidenceTools(SyntheticDataSource data, TransactionClaimRepository transactions,
                         CapstoneProperties properties) {
        this.data = data;
        this.transactions = transactions;
        this.properties = properties;
    }

    public TransactionDetails getTransactionDetails(String caseId, String transactionId) {
        requireMaskedRef(transactionId);
        var fixture = data.fixture("transactions", transactionId);
        var claim = transactions.findByCaseIdOrderByTransactionRef(caseId).stream()
                .filter(t -> t.getTransactionRef().equals(transactionId)).findFirst();
        boolean found = claim.isPresent() && fixture.map(f -> f.path("found").asBoolean(true)).orElse(true);
        if (!found) {
            return new TransactionDetails(false, transactionId, null, null, null, null, null, null, null, null,
                    List.of("Transaction reference not found in synthetic ledger"), PROVENANCE);
        }
        TransactionClaimEntity txn = claim.get();
        Instant timestamp = txn.getTimestamp() != null ? txn.getTimestamp()
                : fixture.map(f -> f.path("timestamp").asText(null)).map(Instant::parse)
                .orElse(Instant.parse("2026-12-01T00:00:00Z")
                        .plus(Duration.ofMinutes(data.stableByte("txn", transactionId, 0) * 37L)));
        String status = fixture.map(f -> f.path("status").asText(null)).orElse(txn.getStatus().name());
        String authentication = fixture.map(f -> f.path("authentication").asText(null))
                .orElseGet(() -> deriveAuthentication(txn));
        String fingerprint = fingerprint(txn.getMerchant(), txn.getAmount(), txn.getCurrency(), timestamp);
        List<String> timeline = new ArrayList<>();
        timeline.add("AUTHORISED " + timestamp);
        if ("POSTED".equals(status)) {
            timeline.add("POSTED " + timestamp.plus(Duration.ofDays(1)));
        }
        return new TransactionDetails(true, transactionId, status, txn.getChannel().name(), timestamp,
                txn.getAmount(), txn.getCurrency(), maskMerchant(txn.getMerchant()), authentication, fingerprint,
                timeline, PROVENANCE);
    }

    public CustomerRiskSignals getCustomerRiskSignals(String customerRef) {
        requireMaskedRef(customerRef);
        var fixture = data.fixture("customers", customerRef);
        List<RiskSignal> signals = new ArrayList<>();
        String ageBand;
        if (fixture.isPresent()) {
            ageBand = fixture.get().path("accountAgeBand").asText("OVER_2_YEARS");
            for (JsonNode s : fixture.get().path("signals")) {
                signals.add(new RiskSignal(s.path("code").asText(), Severity.valueOf(s.path("severity").asText()),
                        PROVENANCE));
            }
        } else {
            int b = data.stableByte("customer", customerRef, 0);
            ageBand = b % 3 == 0 ? "UNDER_6_MONTHS" : b % 3 == 1 ? "SIX_TO_24_MONTHS" : "OVER_2_YEARS";
            if (data.stableByte("customer", customerRef, 1) % 4 == 0) {
                signals.add(new RiskSignal("RECENT_CREDENTIAL_RESET", Severity.MEDIUM, PROVENANCE));
            }
        }
        return new CustomerRiskSignals(customerRef, ageBand, List.copyOf(signals), PROVENANCE);
    }

    public DeviceGeoSignals checkDeviceAndGeoSignals(String customerRef, String transactionId) {
        requireMaskedRef(customerRef);
        requireMaskedRef(transactionId);
        var fixture = data.fixture("devices", customerRef);
        if (fixture.isPresent()) {
            JsonNode f = fixture.get();
            return new DeviceGeoSignals(customerRef, transactionId, f.path("newDevice").asBoolean(),
                    f.path("knownDeviceAgeDays").asInt(), f.path("geoDistanceKm").asInt(),
                    f.path("impossibleTravel").asBoolean(), f.path("confidence").asDouble(0.8), PROVENANCE);
        }
        int b0 = data.stableByte("device", customerRef + "|" + transactionId, 0);
        int b1 = data.stableByte("device", customerRef + "|" + transactionId, 1);
        boolean newDevice = b0 % 5 == 0;
        int distance = b1 * 12;
        return new DeviceGeoSignals(customerRef, transactionId, newDevice, newDevice ? 0 : 30 + b0, distance,
                distance > 2500, 0.6 + (b0 % 30) / 100.0, PROVENANCE);
    }

    public MerchantRiskSignals getMerchantRiskSignals(String merchantRef) {
        requireMaskedRef(merchantRef);
        var fixture = data.fixture("merchants", merchantRef);
        if (fixture.isPresent()) {
            JsonNode f = fixture.get();
            List<String> flags = new ArrayList<>();
            f.path("riskFlags").forEach(n -> flags.add(n.asText()));
            return new MerchantRiskSignals(merchantRef, f.path("category").asText(),
                    f.path("disputeRateBand").asText(), List.copyOf(flags), PROVENANCE);
        }
        int b = data.stableByte("merchant", merchantRef, 0);
        String band = b % 5 == 0 ? "HIGH" : b % 2 == 0 ? "MEDIUM" : "LOW";
        String[] categories = {"RETAIL", "DIGITAL_SERVICES", "TRAVEL", "GROCERY", "ELECTRONICS"};
        return new MerchantRiskSignals(merchantRef, categories[b % categories.length], band, List.of(), PROVENANCE);
    }

    public PriorDisputes getPriorDisputes(String customerRef) {
        requireMaskedRef(customerRef);
        var fixture = data.fixture("priorDisputes", customerRef);
        Map<String, Integer> outcomes = new LinkedHashMap<>();
        if (fixture.isPresent()) {
            JsonNode f = fixture.get();
            f.path("outcomes").fields().forEachRemaining(e -> outcomes.put(e.getKey(), e.getValue().asInt()));
            return new PriorDisputes(customerRef, f.path("last90Days").asInt(), f.path("last365Days").asInt(),
                    outcomes, PROVENANCE);
        }
        int b = data.stableByte("disputes", customerRef, 0);
        int year = b % 3;
        if (year > 0) {
            outcomes.put("RESOLVED_CUSTOMER_FAVOUR", year);
        }
        return new PriorDisputes(customerRef, b % 7 == 0 ? 1 : 0, year, outcomes, PROVENANCE);
    }

    public SlaResult calculateCaseSla(Route route, RiskLevel riskLevel, Instant reportedAt) {
        int base = properties.getSla().getBaseHours().getOrDefault(route.name(), 48);
        long hours = riskLevel == RiskLevel.HIGH
                ? Math.max(1, Math.round(base * properties.getSla().getHighRiskFactor())) : base;
        String queue = route.name().replace('_', '-') + "-QUEUE";
        String explanation = "Base target " + base + "h for " + route + (riskLevel == RiskLevel.HIGH
                ? ", reduced by high-risk factor " + properties.getSla().getHighRiskFactor() : "")
                + "; measured from case report time (training configuration, not a regulatory deadline).";
        return new SlaResult(queue, reportedAt.plus(Duration.ofHours(hours)), hours, explanation);
    }

    public static String fingerprint(String merchant, BigDecimal amount, String currency, Instant timestamp) {
        long tenMinuteBucket = timestamp.getEpochSecond() / 600;
        return Hashing.sha256(merchant + "|" + amount.stripTrailingZeros().toPlainString() + "|" + currency + "|"
                + tenMinuteBucket).substring(0, 16);
    }

    private String deriveAuthentication(TransactionClaimEntity txn) {
        return switch (txn.getChannel()) {
            case ECOMMERCE, MOTO, RECURRING ->
                    data.stableByte("auth", txn.getTransactionRef(), 0) % 2 == 0 ? "THREE_DS_PASSED"
                            : "THREE_DS_NOT_ATTEMPTED";
            case POS, ATM -> "CHIP_AND_PIN";
            case CONTACTLESS -> "CONTACTLESS_NO_CVM";
        };
    }

    private static String maskMerchant(String merchant) {
        return merchant.length() <= 6 ? merchant : merchant.substring(0, 6) + "***" + merchant.substring(
                merchant.length() - 2);
    }

    private static void requireMaskedRef(String ref) {
        if (ref == null || !MASKED_REF.matcher(ref).matches()) {
            throw new IllegalArgumentException("Reference must be a masked token such as TXN-801 or CUST-9F2A");
        }
    }
}
