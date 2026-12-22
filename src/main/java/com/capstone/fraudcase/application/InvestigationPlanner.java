package com.capstone.fraudcase.application;

import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.domain.CaseSnapshot;
import com.capstone.fraudcase.domain.CaseSnapshot.TransactionSnapshot;
import com.capstone.fraudcase.domain.Enums.Classification;
import com.capstone.fraudcase.domain.InvestigationPlan;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.capstone.fraudcase.tools.EvidenceTools.*;

/**
 * Deterministic planning step: classifies the initial intent from validated intake fields and selects which approved
 * tools are required (always run by the orchestrator) and which are optional (selected by the model in LLM mode,
 * all run in rules mode).
 */
@Component
public class InvestigationPlanner {

    private final CapstoneProperties properties;

    public InvestigationPlanner(CapstoneProperties properties) {
        this.properties = properties;
    }

    public Classification initialIntent(CaseSnapshot c) {
        if (c.claimedIssue() == null) {
            return Classification.INSUFFICIENT_EVIDENCE;
        }
        return switch (c.claimedIssue()) {
            case DUPLICATE_CHARGE -> Classification.DUPLICATE_OR_PROCESSING_ERROR;
            case UNAUTHORISED -> hasRepeatedFingerprintShape(c) && Boolean.TRUE.equals(c.recognisesMerchant())
                    ? Classification.DUPLICATE_OR_PROCESSING_ERROR : Classification.UNAUTHORISED_TRANSACTION;
            case NOT_RECEIVED, CANCELLED_STILL_CHARGED, INCORRECT_AMOUNT -> Classification.MERCHANT_OR_BILLING_DISPUTE;
            case QUERY -> Classification.CUSTOMER_QUERY;
        };
    }

    public InvestigationPlan plan(CaseSnapshot c) {
        Classification intent = initialIntent(c);
        List<String> required = new ArrayList<>(List.of(GET_TRANSACTION_DETAILS, GET_CUSTOMER_RISK_SIGNALS,
                RETRIEVE_POLICY_EVIDENCE));
        List<String> optional = new ArrayList<>();
        List<String> steps = new ArrayList<>();
        steps.add("Validate intake and confirm consent to investigate");
        steps.add("Look up each disputed transaction (" + c.transactions().size() + ") and check for duplicate "
                + "fingerprints");
        steps.add("Review customer behavioural risk signals");
        switch (intent) {
            case UNAUTHORISED_TRANSACTION -> {
                required.add(CHECK_DEVICE_AND_GEO_SIGNALS);
                optional.addAll(List.of(GET_MERCHANT_RISK_SIGNALS, GET_PRIOR_DISPUTES));
                steps.add("Compare device and location with recent known patterns");
                steps.add("Check merchant risk profile and prior dispute history (optional)");
            }
            case MERCHANT_OR_BILLING_DISPUTE -> {
                optional.addAll(List.of(GET_MERCHANT_RISK_SIGNALS, GET_PRIOR_DISPUTES, CHECK_DEVICE_AND_GEO_SIGNALS));
                steps.add("Check merchant profile and prior disputes for fulfilment/billing context (optional)");
            }
            case DUPLICATE_OR_PROCESSING_ERROR -> {
                optional.addAll(List.of(GET_MERCHANT_RISK_SIGNALS, GET_PRIOR_DISPUTES));
                steps.add("Check merchant incident flags that may explain a processing error (optional)");
            }
            default -> optional.addAll(List.of(GET_MERCHANT_RISK_SIGNALS, GET_PRIOR_DISPUTES));
        }
        steps.add("Retrieve approved policy passages above the similarity threshold");
        steps.add("Identify contradictions and missing evidence; produce a schema-validated recommendation");
        steps.add("Calculate the training SLA for the recommended route and hand over for human review");
        required.add(CALCULATE_CASE_SLA);
        return new InvestigationPlan(intent.name(), steps, required, optional, String.join(" | ",
                policyQueries(intent)));
    }

    public List<String> policyQueries(Classification intent) {
        var queries = properties.getKnowledge().getIntentQueries();
        List<String> result = new ArrayList<>();
        String primary = queries.get(intent.name());
        if (primary != null) {
            result.add(primary);
        }
        String common = queries.get("COMMON");
        if (common != null && intent != Classification.CUSTOMER_QUERY) {
            result.add(common);
        }
        if (result.isEmpty()) {
            result.add(intent.name().replace('_', ' ').toLowerCase());
        }
        return result;
    }

    private static boolean hasRepeatedFingerprintShape(CaseSnapshot c) {
        Set<String> seen = new HashSet<>();
        for (TransactionSnapshot t : c.transactions()) {
            if (!seen.add(t.merchant() + "|" + t.amount().stripTrailingZeros() + "|" + t.currency())) {
                return true;
            }
        }
        return false;
    }
}
