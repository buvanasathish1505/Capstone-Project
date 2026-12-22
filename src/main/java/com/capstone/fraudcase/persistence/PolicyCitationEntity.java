package com.capstone.fraudcase.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "policy_citation")
public class PolicyCitationEntity {

    @Id
    private String citationId;
    private String recommendationId;
    private String source;
    private String section;
    private String chunkId;
    private String documentId;
    @Column(name = "doc_version")
    private String version;
    private Double score;

    protected PolicyCitationEntity() {
    }

    public PolicyCitationEntity(String citationId, String recommendationId, String source, String section,
                                String chunkId, String documentId, String version, Double score) {
        this.citationId = citationId;
        this.recommendationId = recommendationId;
        this.source = source;
        this.section = section;
        this.chunkId = chunkId;
        this.documentId = documentId;
        this.version = version;
        this.score = score;
    }

    public String getCitationId() { return citationId; }
    public String getRecommendationId() { return recommendationId; }
    public String getSource() { return source; }
    public String getSection() { return section; }
    public String getChunkId() { return chunkId; }
    public String getDocumentId() { return documentId; }
    public String getVersion() { return version; }
    public Double getScore() { return score; }
}
