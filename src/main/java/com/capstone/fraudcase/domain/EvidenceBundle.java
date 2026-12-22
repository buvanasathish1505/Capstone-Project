package com.capstone.fraudcase.domain;

import com.capstone.fraudcase.domain.Enums.Severity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Evidence gathered through approved tools for one analysis run. Mutable while the run is collecting. */
public class EvidenceBundle {

    private final List<EvidenceSignal> signals = new ArrayList<>();
    private final Set<String> toolTraceIds = new LinkedHashSet<>();
    private final Set<String> toolsInvoked = new LinkedHashSet<>();
    private final Set<String> missingInformation = new LinkedHashSet<>();
    private final Set<String> missingRequiredEvidence = new LinkedHashSet<>();
    private final Set<String> contradictions = new LinkedHashSet<>();
    private final Set<String> duplicateFingerprints = new LinkedHashSet<>();
    private final Set<String> injectionIndicators = new LinkedHashSet<>();
    private final Map<String, String> fingerprints = new LinkedHashMap<>();
    private final Map<String, PolicyChunk> retrievedChunks = new LinkedHashMap<>();
    private final Map<String, String> retrievedBy = new LinkedHashMap<>();
    private final Set<String> modelSelectedTools = new LinkedHashSet<>();

    public synchronized void recordFingerprint(String transactionId, String fingerprint) {
        fingerprints.put(transactionId, fingerprint);
    }

    public synchronized Map<String, String> fingerprints() {
        return Map.copyOf(fingerprints);
    }

    public synchronized void addRetrievedChunks(List<PolicyChunk> chunks, String by) {
        for (PolicyChunk c : chunks) {
            PolicyChunk existing = retrievedChunks.get(c.chunkId());
            if (existing == null || existing.score() < c.score()) {
                retrievedChunks.put(c.chunkId(), c);
                retrievedBy.putIfAbsent(c.chunkId(), by);
            }
        }
    }

    public synchronized List<PolicyChunk> retrievedChunks() {
        return retrievedChunks.values().stream()
                .sorted(java.util.Comparator.comparingDouble(PolicyChunk::score).reversed()).toList();
    }

    public synchronized String retrievedBy(String chunkId) {
        return retrievedBy.getOrDefault(chunkId, "ORCHESTRATOR");
    }

    public synchronized void recordModelSelectedTool(String tool) {
        modelSelectedTools.add(tool);
    }

    public synchronized List<String> modelSelectedTools() {
        return List.copyOf(modelSelectedTools);
    }

    public synchronized void addSignal(EvidenceSignal signal) {
        signals.add(signal);
    }

    public synchronized void recordTool(String toolName, String traceId) {
        toolsInvoked.add(toolName);
        toolTraceIds.add(traceId);
    }

    public synchronized void addMissingInformation(String item) {
        missingInformation.add(item);
    }

    public synchronized void addMissingRequiredEvidence(String item) {
        missingRequiredEvidence.add(item);
        missingInformation.add(item);
    }

    public synchronized void addContradiction(String item) {
        contradictions.add(item);
    }

    public synchronized void addDuplicateFingerprint(String fingerprint) {
        duplicateFingerprints.add(fingerprint);
    }

    public synchronized void addInjectionIndicator(String indicator) {
        injectionIndicators.add(indicator);
    }

    public synchronized List<EvidenceSignal> signals() {
        return List.copyOf(signals);
    }

    public synchronized List<EvidenceSignal> signalsWithSeverity(Severity severity) {
        return signals.stream().filter(s -> s.severity() == severity).toList();
    }

    public synchronized boolean hasSignal(String type) {
        return signals.stream().anyMatch(s -> s.type().equals(type));
    }

    public synchronized List<String> toolTraceIds() {
        return List.copyOf(toolTraceIds);
    }

    public synchronized List<String> toolsInvoked() {
        return List.copyOf(toolsInvoked);
    }

    public synchronized List<String> missingInformation() {
        return List.copyOf(missingInformation);
    }

    public synchronized List<String> missingRequiredEvidence() {
        return List.copyOf(missingRequiredEvidence);
    }

    public synchronized List<String> contradictions() {
        return List.copyOf(contradictions);
    }

    public synchronized List<String> duplicateFingerprints() {
        return List.copyOf(duplicateFingerprints);
    }

    public synchronized List<String> injectionIndicators() {
        return List.copyOf(injectionIndicators);
    }
}
