package com.capstone.fraudcase.persistence;

import java.util.List;

public interface ToolTraceRepository extends AppendOnlyRepository<ToolTraceEntity, String> {
    List<ToolTraceEntity> findByCaseIdAndRunIdOrderByCreatedAt(String caseId, String runId);

    List<ToolTraceEntity> findByCaseIdOrderByCreatedAt(String caseId);
}
