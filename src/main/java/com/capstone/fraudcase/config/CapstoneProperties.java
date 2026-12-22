package com.capstone.fraudcase.config;

import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertFalse;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Validated
@ConfigurationProperties(prefix = "capstone")
public class CapstoneProperties {

    private ProcessorMode processorMode = ProcessorMode.LLM;

    @AssertTrue(message = "capstone.human-review-required must stay true: recommendations are advisory only")
    private boolean humanReviewRequired = true;

    @Valid
    private final Retrieval retrieval = new Retrieval();
    @Valid
    private final Tools tools = new Tools();
    @Valid
    private final Safety safety = new Safety();
    @Valid
    private final Rules rules = new Rules();
    @Valid
    private final Sla sla = new Sla();
    @Valid
    private final Llm llm = new Llm();
    @Valid
    private final Memory memory = new Memory();
    @Valid
    private final Embedding embedding = new Embedding();
    @Valid
    private final Knowledge knowledge = new Knowledge();

    public ProcessorMode getProcessorMode() { return processorMode; }
    public void setProcessorMode(ProcessorMode processorMode) { this.processorMode = processorMode; }
    public boolean isHumanReviewRequired() { return humanReviewRequired; }
    public void setHumanReviewRequired(boolean humanReviewRequired) { this.humanReviewRequired = humanReviewRequired; }
    public Retrieval getRetrieval() { return retrieval; }
    public Tools getTools() { return tools; }
    public Safety getSafety() { return safety; }
    public Rules getRules() { return rules; }
    public Sla getSla() { return sla; }
    public Llm getLlm() { return llm; }
    public Memory getMemory() { return memory; }
    public Embedding getEmbedding() { return embedding; }
    public Knowledge getKnowledge() { return knowledge; }

    public static class Retrieval {
        @Min(1)
        private int topK = 4;
        @DecimalMin("0.0") @DecimalMax("1.0")
        private double similarityThreshold = 0.72;

        public int getTopK() { return topK; }
        public void setTopK(int topK) { this.topK = topK; }
        public double getSimilarityThreshold() { return similarityThreshold; }
        public void setSimilarityThreshold(double similarityThreshold) { this.similarityThreshold = similarityThreshold; }
    }

    public static class Tools {
        @NotBlank
        private String deterministicSeed = "training-v1";
        @Min(50)
        private long timeoutMs = 2000;
        @Min(1)
        private int maxModelToolCalls = 8;

        public String getDeterministicSeed() { return deterministicSeed; }
        public void setDeterministicSeed(String deterministicSeed) { this.deterministicSeed = deterministicSeed; }
        public long getTimeoutMs() { return timeoutMs; }
        public void setTimeoutMs(long timeoutMs) { this.timeoutMs = timeoutMs; }
        public int getMaxModelToolCalls() { return maxModelToolCalls; }
        public void setMaxModelToolCalls(int maxModelToolCalls) { this.maxModelToolCalls = maxModelToolCalls; }
    }

    public static class Safety {
        @AssertFalse(message = "Financial actions are out of scope and cannot be enabled")
        private boolean allowFinancialActions = false;
        @AssertFalse(message = "Automatic customer contact is out of scope and cannot be enabled")
        private boolean allowCustomerContact = false;

        public boolean isAllowFinancialActions() { return allowFinancialActions; }
        public void setAllowFinancialActions(boolean allowFinancialActions) { this.allowFinancialActions = allowFinancialActions; }
        public boolean isAllowCustomerContact() { return allowCustomerContact; }
        public void setAllowCustomerContact(boolean allowCustomerContact) { this.allowCustomerContact = allowCustomerContact; }
    }

    public static class Rules {
        @Min(1)
        private int highSeverityMinSignals = 2;
        @Min(1)
        private int highSeverityMinDistinctSources = 2;
        @DecimalMin("0.0") @DecimalMax("1.0")
        private double contradictionConfidencePenalty = 0.25;
        @DecimalMin("0.0") @DecimalMax("1.0")
        private double contradictionManualReviewBelow = 0.5;
        /** Rule id -> priority (lower runs first). Rules absent from the map are disabled. */
        private Map<String, Integer> priorities = new LinkedHashMap<>();

        public int getHighSeverityMinSignals() { return highSeverityMinSignals; }
        public void setHighSeverityMinSignals(int v) { this.highSeverityMinSignals = v; }
        public int getHighSeverityMinDistinctSources() { return highSeverityMinDistinctSources; }
        public void setHighSeverityMinDistinctSources(int v) { this.highSeverityMinDistinctSources = v; }
        public double getContradictionConfidencePenalty() { return contradictionConfidencePenalty; }
        public void setContradictionConfidencePenalty(double v) { this.contradictionConfidencePenalty = v; }
        public double getContradictionManualReviewBelow() { return contradictionManualReviewBelow; }
        public void setContradictionManualReviewBelow(double v) { this.contradictionManualReviewBelow = v; }
        public Map<String, Integer> getPriorities() { return priorities; }
        public void setPriorities(Map<String, Integer> priorities) { this.priorities = priorities; }
    }

    public static class Sla {
        /** Route -> base target handling hours. */
        private Map<String, Integer> baseHours = new LinkedHashMap<>();
        @DecimalMin("0.1") @DecimalMax("1.0")
        private double highRiskFactor = 0.5;

        public Map<String, Integer> getBaseHours() { return baseHours; }
        public void setBaseHours(Map<String, Integer> baseHours) { this.baseHours = baseHours; }
        public double getHighRiskFactor() { return highRiskFactor; }
        public void setHighRiskFactor(double highRiskFactor) { this.highRiskFactor = highRiskFactor; }
    }

    public static class Llm {
        @Min(1)
        private int maxAttempts = 2;
        private FailureFallback onFailure = FailureFallback.MANUAL_REVIEW;
        private boolean storeRawResponse = false;
        @NotBlank
        private String promptVersion = "fraud-triage-v1";

        public int getMaxAttempts() { return maxAttempts; }
        public void setMaxAttempts(int maxAttempts) { this.maxAttempts = maxAttempts; }
        public FailureFallback getOnFailure() { return onFailure; }
        public void setOnFailure(FailureFallback onFailure) { this.onFailure = onFailure; }
        public boolean isStoreRawResponse() { return storeRawResponse; }
        public void setStoreRawResponse(boolean storeRawResponse) { this.storeRawResponse = storeRawResponse; }
        public String getPromptVersion() { return promptVersion; }
        public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }
    }

    public enum FailureFallback { MANUAL_REVIEW, RULES }

    public static class Memory {
        @Min(2)
        private int maxMessages = 20;
        @Min(1)
        private int retentionDays = 30;

        public int getMaxMessages() { return maxMessages; }
        public void setMaxMessages(int maxMessages) { this.maxMessages = maxMessages; }
        public int getRetentionDays() { return retentionDays; }
        public void setRetentionDays(int retentionDays) { this.retentionDays = retentionDays; }
    }

    public static class Embedding {
        /** ollama = configured Spring AI embedding model; local = deterministic hashing embedding (offline/tests). */
        private String provider = "ollama";
        @Min(64)
        private int localDimensions = 512;

        public String getProvider() { return provider; }
        public void setProvider(String provider) { this.provider = provider; }
        public int getLocalDimensions() { return localDimensions; }
        public void setLocalDimensions(int localDimensions) { this.localDimensions = localDimensions; }
    }

    public static class Knowledge {
        private List<String> approvedLocations = List.of("classpath:knowledge/*.md");
        private boolean ingestOnStartup = true;
        /** Investigation intent -> retrieval query. */
        private Map<String, String> intentQueries = new LinkedHashMap<>();

        public List<String> getApprovedLocations() { return approvedLocations; }
        public void setApprovedLocations(List<String> approvedLocations) { this.approvedLocations = approvedLocations; }
        public boolean isIngestOnStartup() { return ingestOnStartup; }
        public void setIngestOnStartup(boolean ingestOnStartup) { this.ingestOnStartup = ingestOnStartup; }
        public Map<String, String> getIntentQueries() { return intentQueries; }
        public void setIntentQueries(Map<String, String> intentQueries) { this.intentQueries = intentQueries; }
    }
}
