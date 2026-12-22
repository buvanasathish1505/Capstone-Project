package com.capstone.fraudcase.persistence;

import java.util.List;

public interface EvidenceItemRepository extends AppendOnlyRepository<EvidenceItemEntity, String> {
    List<EvidenceItemEntity> findByCaseIdAndRunIdOrderByObservedAt(String caseId, String runId);
}
