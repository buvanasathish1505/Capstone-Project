package com.capstone.fraudcase.persistence;

import java.util.List;
import java.util.Optional;

public interface RecommendationRepository extends AppendOnlyRepository<RecommendationEntity, String> {
    List<RecommendationEntity> findByCaseIdOrderByCreatedAtAsc(String caseId);

    Optional<RecommendationEntity> findFirstByCaseIdOrderByCreatedAtDesc(String caseId);

    Optional<RecommendationEntity> findFirstByCaseIdAndIdempotencyKey(String caseId, String idempotencyKey);
}
