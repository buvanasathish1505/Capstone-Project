package com.capstone.fraudcase.tools;

import com.capstone.fraudcase.domain.Enums.Severity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Structured, provenance-tagged results returned by the approved evidence tools. */
public final class ToolResults {
    private ToolResults() {
    }

    public static final String PROVENANCE = "synthetic-mock:training-only";

    public record TransactionDetails(boolean found, String transactionId, String status, String channel,
                                     Instant timestamp, BigDecimal amount, String currency, String maskedMerchant,
                                     String authentication, String fingerprint, List<String> timeline,
                                     String provenance) {
    }

    public record RiskSignal(String code, Severity severity, String provenance) {
    }

    public record CustomerRiskSignals(String customerRef, String accountAgeBand, List<RiskSignal> signals,
                                      String provenance) {
    }

    public record DeviceGeoSignals(String customerRef, String transactionId, boolean newDevice, int knownDeviceAgeDays,
                                   int geoDistanceKm, boolean impossibleTravel, double confidence,
                                   String provenance) {
    }

    public record MerchantRiskSignals(String merchantRef, String category, String disputeRateBand,
                                      List<String> riskFlags, String provenance) {
    }

    public record PriorDisputes(String customerRef, int last90Days, int last365Days, Map<String, Integer> outcomes,
                                String provenance) {
    }

    public record AuditAck(String eventId, Instant timestamp) {
    }
}
