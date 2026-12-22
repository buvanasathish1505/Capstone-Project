package com.capstone.fraudcase.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "knowledge_document")
public class KnowledgeDocumentEntity {

    @Id
    private String documentId;
    private String version;
    private String status;
    private String owner;
    private String effectiveDate;
    private String source;
    private String contentHash;
    private int chunkCount;
    private Instant ingestedAt;

    public String getDocumentId() { return documentId; }
    public void setDocumentId(String v) { this.documentId = v; }
    public String getVersion() { return version; }
    public void setVersion(String v) { this.version = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }
    public String getOwner() { return owner; }
    public void setOwner(String v) { this.owner = v; }
    public String getEffectiveDate() { return effectiveDate; }
    public void setEffectiveDate(String v) { this.effectiveDate = v; }
    public String getSource() { return source; }
    public void setSource(String v) { this.source = v; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String v) { this.contentHash = v; }
    public int getChunkCount() { return chunkCount; }
    public void setChunkCount(int v) { this.chunkCount = v; }
    public Instant getIngestedAt() { return ingestedAt; }
    public void setIngestedAt(Instant v) { this.ingestedAt = v; }
}
