package com.capstone.fraudcase.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

@Entity
@Immutable
@Table(name = "retrieved_chunk")
public class RetrievedChunkEntity {

    @Id
    private String id;
    private String caseId;
    private String runId;
    private String queryText;
    private String chunkId;
    private String documentId;
    @Column(name = "doc_version")
    private String version;
    private String source;
    private String section;
    private String sectionTitle;
    private double score;
    private String excerpt;
    private String retrievedBy;
    private Instant retrievedAt;

    protected RetrievedChunkEntity() {
    }

    public RetrievedChunkEntity(String id, String caseId, String runId, String queryText, String chunkId,
                                String documentId, String version, String source, String section,
                                String sectionTitle, double score, String excerpt, String retrievedBy,
                                Instant retrievedAt) {
        this.id = id;
        this.caseId = caseId;
        this.runId = runId;
        this.queryText = queryText;
        this.chunkId = chunkId;
        this.documentId = documentId;
        this.version = version;
        this.source = source;
        this.section = section;
        this.sectionTitle = sectionTitle;
        this.score = score;
        this.excerpt = excerpt;
        this.retrievedBy = retrievedBy;
        this.retrievedAt = retrievedAt;
    }

    public String getId() { return id; }
    public String getCaseId() { return caseId; }
    public String getRunId() { return runId; }
    public String getQueryText() { return queryText; }
    public String getChunkId() { return chunkId; }
    public String getDocumentId() { return documentId; }
    public String getVersion() { return version; }
    public String getSource() { return source; }
    public String getSection() { return section; }
    public String getSectionTitle() { return sectionTitle; }
    public double getScore() { return score; }
    public String getExcerpt() { return excerpt; }
    public String getRetrievedBy() { return retrievedBy; }
    public Instant getRetrievedAt() { return retrievedAt; }
}
