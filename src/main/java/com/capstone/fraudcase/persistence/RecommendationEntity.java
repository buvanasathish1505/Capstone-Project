package com.capstone.fraudcase.persistence;

import com.capstone.fraudcase.domain.Enums.Classification;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.RiskLevel;
import com.capstone.fraudcase.domain.Enums.Route;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.List;

/** Immutable once saved: a human override is stored as a separate HumanReview, never by editing this row. */
@Entity
@Immutable
@Table(name = "recommendation")
public class RecommendationEntity {

    @Id
    private String recommendationId;
    private String caseId;
    private String runId;
    @Enumerated(EnumType.STRING)
    private ProcessorMode mode;
    @Enumerated(EnumType.STRING)
    private Classification classification;
    @Enumerated(EnumType.STRING)
    private Route route;
    @Enumerated(EnumType.STRING)
    private RiskLevel risk;
    private double confidence;
    private boolean humanReviewRequired;
    private String rationale;
    @Convert(converter = StringListConverter.class)
    private List<String> evidenceSummary;
    @Convert(converter = StringListConverter.class)
    private List<String> missingInformation;
    @Convert(converter = StringListConverter.class)
    private List<String> contradictions;
    @Convert(converter = StringListConverter.class)
    private List<String> rulesFired;
    @Convert(converter = StringListConverter.class)
    private List<String> ruleInputFacts;
    private String idempotencyKey;
    @Convert(converter = StringListConverter.class)
    private List<String> toolTraceIds;
    @Convert(converter = StringListConverter.class)
    private List<String> guardrailsApplied;
    @Convert(converter = StringListConverter.class)
    private List<String> planSteps;
    private boolean schemaValid;
    @Convert(converter = StringListConverter.class)
    private List<String> validationErrors;
    private boolean fallbackUsed;
    private String modelName;
    private String promptVersion;
    private String configVersion;
    private String slaQueue;
    private Instant slaTargetAt;
    private String slaExplanation;
    private Instant createdAt;

    public String getRecommendationId() { return recommendationId; }
    public void setRecommendationId(String v) { this.recommendationId = v; }
    public String getCaseId() { return caseId; }
    public void setCaseId(String v) { this.caseId = v; }
    public String getRunId() { return runId; }
    public void setRunId(String v) { this.runId = v; }
    public ProcessorMode getMode() { return mode; }
    public void setMode(ProcessorMode v) { this.mode = v; }
    public Classification getClassification() { return classification; }
    public void setClassification(Classification v) { this.classification = v; }
    public Route getRoute() { return route; }
    public void setRoute(Route v) { this.route = v; }
    public RiskLevel getRisk() { return risk; }
    public void setRisk(RiskLevel v) { this.risk = v; }
    public double getConfidence() { return confidence; }
    public void setConfidence(double v) { this.confidence = v; }
    public boolean isHumanReviewRequired() { return humanReviewRequired; }
    public void setHumanReviewRequired(boolean v) { this.humanReviewRequired = v; }
    public String getRationale() { return rationale; }
    public void setRationale(String v) { this.rationale = v; }
    public List<String> getEvidenceSummary() { return evidenceSummary; }
    public void setEvidenceSummary(List<String> v) { this.evidenceSummary = v; }
    public List<String> getMissingInformation() { return missingInformation; }
    public void setMissingInformation(List<String> v) { this.missingInformation = v; }
    public List<String> getContradictions() { return contradictions; }
    public void setContradictions(List<String> v) { this.contradictions = v; }
    public List<String> getRulesFired() { return rulesFired; }
    public void setRulesFired(List<String> v) { this.rulesFired = v; }
    public List<String> getRuleInputFacts() { return ruleInputFacts; }
    public void setRuleInputFacts(List<String> v) { this.ruleInputFacts = v; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String v) { this.idempotencyKey = v; }
    public List<String> getToolTraceIds() { return toolTraceIds; }
    public void setToolTraceIds(List<String> v) { this.toolTraceIds = v; }
    public List<String> getGuardrailsApplied() { return guardrailsApplied; }
    public void setGuardrailsApplied(List<String> v) { this.guardrailsApplied = v; }
    public List<String> getPlanSteps() { return planSteps; }
    public void setPlanSteps(List<String> v) { this.planSteps = v; }
    public boolean isSchemaValid() { return schemaValid; }
    public void setSchemaValid(boolean v) { this.schemaValid = v; }
    public List<String> getValidationErrors() { return validationErrors; }
    public void setValidationErrors(List<String> v) { this.validationErrors = v; }
    public boolean isFallbackUsed() { return fallbackUsed; }
    public void setFallbackUsed(boolean v) { this.fallbackUsed = v; }
    public String getModelName() { return modelName; }
    public void setModelName(String v) { this.modelName = v; }
    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String v) { this.promptVersion = v; }
    public String getConfigVersion() { return configVersion; }
    public void setConfigVersion(String v) { this.configVersion = v; }
    public String getSlaQueue() { return slaQueue; }
    public void setSlaQueue(String v) { this.slaQueue = v; }
    public Instant getSlaTargetAt() { return slaTargetAt; }
    public void setSlaTargetAt(Instant v) { this.slaTargetAt = v; }
    public String getSlaExplanation() { return slaExplanation; }
    public void setSlaExplanation(String v) { this.slaExplanation = v; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant v) { this.createdAt = v; }
}
