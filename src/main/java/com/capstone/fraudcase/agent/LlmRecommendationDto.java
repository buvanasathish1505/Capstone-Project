package com.capstone.fraudcase.agent;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

/** Raw structured output requested from the model. Validated by {@link RecommendationValidator} before use. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LlmRecommendationDto(
        @JsonPropertyDescription("One of UNAUTHORISED_TRANSACTION, MERCHANT_OR_BILLING_DISPUTE, "
                + "DUPLICATE_OR_PROCESSING_ERROR, CUSTOMER_QUERY, INSUFFICIENT_EVIDENCE") String classification,
        @JsonPropertyDescription("One of LOW, MEDIUM, HIGH") String riskLevel,
        @JsonPropertyDescription("One of FRAUD_INVESTIGATION, MERCHANT_DISPUTE, PAYMENT_OPERATIONS, "
                + "SERVICE_RESOLUTION, MANUAL_REVIEW") String recommendedRoute,
        @JsonPropertyDescription("Number between 0 and 1") Double confidence,
        @JsonPropertyDescription("Must always be true") Boolean humanReviewRequired,
        @JsonPropertyDescription("Short observable evidence items taken from tool evidence or case facts")
        List<String> evidenceSummary,
        @JsonPropertyDescription("chunkId values of the policy passages that support the recommendation")
        List<String> policyCitations,
        @JsonPropertyDescription("Evidence that is missing or unavailable") List<String> missingInformation,
        @JsonPropertyDescription("Contradictions between evidence items") List<String> contradictions,
        @JsonPropertyDescription("One to three sentences linked to observable evidence; no hidden reasoning")
        String rationale) {
}
