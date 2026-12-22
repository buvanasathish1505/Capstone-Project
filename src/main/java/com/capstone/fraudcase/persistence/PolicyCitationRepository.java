package com.capstone.fraudcase.persistence;

import java.util.List;

public interface PolicyCitationRepository extends AppendOnlyRepository<PolicyCitationEntity, String> {
    List<PolicyCitationEntity> findByRecommendationId(String recommendationId);
}
