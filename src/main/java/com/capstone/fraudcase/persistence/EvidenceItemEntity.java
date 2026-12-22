package com.capstone.fraudcase.persistence;

import com.capstone.fraudcase.domain.Enums.Severity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

@Entity
@Immutable
@Table(name = "evidence_item")
public class EvidenceItemEntity {

    @Id
    private String evidenceId;
    private String caseId;
    private String runId;
    private String type;
    @Column(name = "signal_value")
    private String value;
    @Enumerated(EnumType.STRING)
    private Severity severity;
    private String source;
    private String traceId;
    private Instant observedAt;

    protected EvidenceItemEntity() {
    }

    public EvidenceItemEntity(String evidenceId, String caseId, String runId, String type, String value,
                              Severity severity, String source, String traceId, Instant observedAt) {
        this.evidenceId = evidenceId;
        this.caseId = caseId;
        this.runId = runId;
        this.type = type;
        this.value = value;
        this.severity = severity;
        this.source = source;
        this.traceId = traceId;
        this.observedAt = observedAt;
    }

    public String getEvidenceId() { return evidenceId; }
    public String getCaseId() { return caseId; }
    public String getRunId() { return runId; }
    public String getType() { return type; }
    public String getValue() { return value; }
    public Severity getSeverity() { return severity; }
    public String getSource() { return source; }
    public String getTraceId() { return traceId; }
    public Instant getObservedAt() { return observedAt; }
}
