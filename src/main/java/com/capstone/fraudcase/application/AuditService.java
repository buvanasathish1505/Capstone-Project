package com.capstone.fraudcase.application;

import com.capstone.fraudcase.domain.Enums.ActorType;
import com.capstone.fraudcase.domain.Hashing;
import com.capstone.fraudcase.persistence.AuditEventEntity;
import com.capstone.fraudcase.persistence.AuditEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Append-only audit trail. Each event stores the hash of its payload and a chain hash over the previous event,
 * so any edit or deletion is detectable by {@link #verifyChain()}.
 */
@Service
public class AuditService {

    public static final String GENESIS = "0".repeat(64);

    private final AuditEventRepository repository;
    private final Clock clock;

    public AuditService(AuditEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public record AuditRecord(String eventId, Instant timestamp) {
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public synchronized AuditRecord append(String caseId, String eventType, ActorType actorType, String actorId,
                                           String summary, String payload) {
        var previous = repository.findFirstByOrderBySequenceNoDesc();
        long sequence = previous.map(e -> e.getSequenceNo() + 1).orElse(1L);
        String prevHash = previous.map(AuditEventEntity::getChainHash).orElse(GENESIS);
        String payloadHash = Hashing.sha256(payload == null ? "" : payload);
        Instant now = clock.instant();
        String eventId = "EVT-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        String safeSummary = truncate(summary, 1000);
        String chainHash = chainHash(prevHash, sequence, caseId, eventType, actorType, actorId, safeSummary,
                payloadHash, now);
        repository.save(new AuditEventEntity(eventId, sequence, caseId, eventType, actorType, actorId, safeSummary,
                payloadHash, prevHash, chainHash, now));
        return new AuditRecord(eventId, now);
    }

    public List<AuditEventEntity> eventsForCase(String caseId) {
        return repository.findByCaseIdOrderBySequenceNoAsc(caseId);
    }

    /** Recomputes the full chain; returns false if any event was altered, removed or reordered. */
    public boolean verifyChain() {
        String prev = GENESIS;
        long expectedSeq = 1;
        for (AuditEventEntity e : repository.findAllByOrderBySequenceNoAsc()) {
            if (e.getSequenceNo() != expectedSeq++ || !e.getPrevHash().equals(prev)) {
                return false;
            }
            String recomputed = chainHash(e.getPrevHash(), e.getSequenceNo(), e.getCaseId(), e.getEventType(),
                    e.getActorType(), e.getActorId(), e.getSummary(), e.getPayloadHash(), e.getOccurredAt());
            if (!recomputed.equals(e.getChainHash())) {
                return false;
            }
            prev = e.getChainHash();
        }
        return true;
    }

    private static String chainHash(String prevHash, long seq, String caseId, String type, ActorType actorType,
                                    String actorId, String summary, String payloadHash, Instant at) {
        return Hashing.sha256(String.join("|", prevHash, Long.toString(seq), String.valueOf(caseId), type,
                actorType.name(), actorId, summary, payloadHash, Long.toString(at.toEpochMilli())));
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max - 3) + "...";
    }
}
