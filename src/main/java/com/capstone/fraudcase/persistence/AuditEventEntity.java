package com.capstone.fraudcase.persistence;

import com.capstone.fraudcase.domain.Enums.ActorType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/** Append-only, hash-chained audit record. Hibernate never issues UPDATEs for @Immutable entities. */
@Entity
@Immutable
@Table(name = "audit_event")
public class AuditEventEntity {

    @Id
    private String eventId;
    private long sequenceNo;
    private String caseId;
    private String eventType;
    @Enumerated(EnumType.STRING)
    private ActorType actorType;
    private String actorId;
    private String summary;
    private String payloadHash;
    private String prevHash;
    private String chainHash;
    private Instant occurredAt;

    protected AuditEventEntity() {
    }

    public AuditEventEntity(String eventId, long sequenceNo, String caseId, String eventType, ActorType actorType,
                            String actorId, String summary, String payloadHash, String prevHash, String chainHash,
                            Instant occurredAt) {
        this.eventId = eventId;
        this.sequenceNo = sequenceNo;
        this.caseId = caseId;
        this.eventType = eventType;
        this.actorType = actorType;
        this.actorId = actorId;
        this.summary = summary;
        this.payloadHash = payloadHash;
        this.prevHash = prevHash;
        this.chainHash = chainHash;
        this.occurredAt = occurredAt;
    }

    public String getEventId() { return eventId; }
    public long getSequenceNo() { return sequenceNo; }
    public String getCaseId() { return caseId; }
    public String getEventType() { return eventType; }
    public ActorType getActorType() { return actorType; }
    public String getActorId() { return actorId; }
    public String getSummary() { return summary; }
    public String getPayloadHash() { return payloadHash; }
    public String getPrevHash() { return prevHash; }
    public String getChainHash() { return chainHash; }
    public Instant getOccurredAt() { return occurredAt; }
}
