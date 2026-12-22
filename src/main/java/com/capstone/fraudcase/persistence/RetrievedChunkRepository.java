package com.capstone.fraudcase.persistence;

import java.util.List;

public interface RetrievedChunkRepository extends AppendOnlyRepository<RetrievedChunkEntity, String> {
    List<RetrievedChunkEntity> findByCaseIdAndRunIdOrderByScoreDesc(String caseId, String runId);
}
