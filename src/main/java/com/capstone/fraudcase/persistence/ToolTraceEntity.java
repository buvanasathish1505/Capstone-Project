package com.capstone.fraudcase.persistence;

import com.capstone.fraudcase.domain.Enums.InvokedBy;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

@Entity
@Immutable
@Table(name = "tool_trace")
public class ToolTraceEntity {

    @Id
    private String traceId;
    private String caseId;
    private String runId;
    private String toolName;
    @Enumerated(EnumType.STRING)
    private InvokedBy invokedBy;
    private String requestSummary;
    private String requestHash;
    private String status;
    private long durationMs;
    private String resultSummary;
    private Instant createdAt;

    protected ToolTraceEntity() {
    }

    public ToolTraceEntity(String traceId, String caseId, String runId, String toolName, InvokedBy invokedBy,
                           String requestSummary, String requestHash, String status, long durationMs,
                           String resultSummary, Instant createdAt) {
        this.traceId = traceId;
        this.caseId = caseId;
        this.runId = runId;
        this.toolName = toolName;
        this.invokedBy = invokedBy;
        this.requestSummary = requestSummary;
        this.requestHash = requestHash;
        this.status = status;
        this.durationMs = durationMs;
        this.resultSummary = resultSummary;
        this.createdAt = createdAt;
    }

    public String getTraceId() { return traceId; }
    public String getCaseId() { return caseId; }
    public String getRunId() { return runId; }
    public String getToolName() { return toolName; }
    public InvokedBy getInvokedBy() { return invokedBy; }
    public String getRequestSummary() { return requestSummary; }
    public String getRequestHash() { return requestHash; }
    public String getStatus() { return status; }
    public long getDurationMs() { return durationMs; }
    public String getResultSummary() { return resultSummary; }
    public Instant getCreatedAt() { return createdAt; }
}
