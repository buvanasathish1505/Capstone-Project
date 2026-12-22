package com.capstone.fraudcase.persistence;

import java.util.List;
import java.util.Optional;

public interface AuditEventRepository extends AppendOnlyRepository<AuditEventEntity, String> {
    List<AuditEventEntity> findByCaseIdOrderBySequenceNoAsc(String caseId);

    List<AuditEventEntity> findAllByOrderBySequenceNoAsc();

    Optional<AuditEventEntity> findFirstByOrderBySequenceNoDesc();
}
