package com.capstone.fraudcase.domain;

import com.capstone.fraudcase.domain.Enums.Classification;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.RiskLevel;
import com.capstone.fraudcase.domain.Enums.Route;

import java.util.ArrayList;
import java.util.List;

/**
 * The shared output contract of every processor (rules, Spring AI). Advisory only: a human reviewer owns the
 * final disposition.
 */
public record FraudCaseRecommendation(
        String caseId,
        ProcessorMode mode,
        Classification classification,
        RiskLevel riskLevel,
        Route recommendedRoute,
        double confidence,
        boolean humanReviewRequired,
        List<String> evidenceSummary,
        List<PolicyCitationView> policyCitations,
        List<String> missingInformation,
        List<String> contradictions,
        List<String> rulesFired,
        List<String> ruleInputFacts,
        List<String> toolTraceIds,
        String rationale,
        List<String> guardrailsApplied,
        boolean schemaValid,
        List<String> validationErrors,
        boolean fallbackUsed,
        String modelName,
        String promptVersion) {

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static Builder builder(String caseId, ProcessorMode mode) {
        return new Builder(caseId, mode);
    }

    public static final class Builder {
        private final String caseId;
        private final ProcessorMode mode;
        private Classification classification = Classification.INSUFFICIENT_EVIDENCE;
        private RiskLevel riskLevel = RiskLevel.MEDIUM;
        private Route route = Route.MANUAL_REVIEW;
        private double confidence = 0.5;
        private List<String> evidenceSummary = new ArrayList<>();
        private List<PolicyCitationView> citations = new ArrayList<>();
        private List<String> missing = new ArrayList<>();
        private List<String> contradictions = new ArrayList<>();
        private List<String> rulesFired = new ArrayList<>();
        private List<String> ruleInputFacts = new ArrayList<>();
        private List<String> toolTraceIds = new ArrayList<>();
        private String rationale = "";
        private List<String> guardrails = new ArrayList<>();
        private boolean schemaValid = true;
        private List<String> validationErrors = new ArrayList<>();
        private boolean fallbackUsed;
        private String modelName;
        private String promptVersion;

        private Builder(String caseId, ProcessorMode mode) {
            this.caseId = caseId;
            this.mode = mode;
        }

        private Builder(FraudCaseRecommendation r) {
            this(r.caseId(), r.mode());
            classification = r.classification();
            riskLevel = r.riskLevel();
            route = r.recommendedRoute();
            confidence = r.confidence();
            evidenceSummary = new ArrayList<>(r.evidenceSummary());
            citations = new ArrayList<>(r.policyCitations());
            missing = new ArrayList<>(r.missingInformation());
            contradictions = new ArrayList<>(r.contradictions());
            rulesFired = new ArrayList<>(r.rulesFired());
            ruleInputFacts = new ArrayList<>(r.ruleInputFacts());
            toolTraceIds = new ArrayList<>(r.toolTraceIds());
            rationale = r.rationale();
            guardrails = new ArrayList<>(r.guardrailsApplied());
            schemaValid = r.schemaValid();
            validationErrors = new ArrayList<>(r.validationErrors());
            fallbackUsed = r.fallbackUsed();
            modelName = r.modelName();
            promptVersion = r.promptVersion();
        }

        public Builder classification(Classification v) { classification = v; return this; }
        public Builder riskLevel(RiskLevel v) { riskLevel = v; return this; }
        public Builder route(Route v) { route = v; return this; }
        public Builder confidence(double v) { confidence = Math.max(0, Math.min(1, Math.round(v * 100) / 100.0)); return this; }
        public Builder evidenceSummary(List<String> v) { evidenceSummary = new ArrayList<>(v); return this; }
        public Builder citations(List<PolicyCitationView> v) { citations = new ArrayList<>(v); return this; }
        public Builder missing(List<String> v) { missing = new ArrayList<>(v); return this; }
        public Builder addMissing(String v) { if (!missing.contains(v)) { missing.add(v); } return this; }
        public Builder contradictions(List<String> v) { contradictions = new ArrayList<>(v); return this; }
        public Builder rule(String id, List<String> facts) { rulesFired.add(id); facts.forEach(f -> ruleInputFacts.add(id + ": " + f)); return this; }
        public Builder toolTraceIds(List<String> v) { toolTraceIds = new ArrayList<>(v); return this; }
        public Builder rationale(String v) { rationale = v; return this; }
        public Builder guardrail(String v) { if (!guardrails.contains(v)) { guardrails.add(v); } return this; }
        public Builder schemaValid(boolean v) { schemaValid = v; return this; }
        public Builder validationErrors(List<String> v) { validationErrors = new ArrayList<>(v); return this; }
        public Builder fallbackUsed(boolean v) { fallbackUsed = v; return this; }
        public Builder modelName(String v) { modelName = v; return this; }
        public Builder promptVersion(String v) { promptVersion = v; return this; }

        public Classification classification() { return classification; }
        public Route route() { return route; }
        public double confidence() { return confidence; }

        /** humanReviewRequired is not settable: every recommendation requires human review. */
        public FraudCaseRecommendation build() {
            return new FraudCaseRecommendation(caseId, mode, classification, riskLevel, route, confidence, true,
                    List.copyOf(evidenceSummary), List.copyOf(citations), List.copyOf(missing),
                    List.copyOf(contradictions), List.copyOf(rulesFired), List.copyOf(ruleInputFacts),
                    List.copyOf(toolTraceIds), rationale, List.copyOf(guardrails), schemaValid,
                    List.copyOf(validationErrors), fallbackUsed, modelName, promptVersion);
        }
    }
}
