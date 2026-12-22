package com.capstone.fraudcase.persistence;

import java.util.List;

public interface HumanReviewRepository extends AppendOnlyRepository<HumanReviewEntity, String> {
    List<HumanReviewEntity> findByCaseIdOrderByReviewedAtAsc(String caseId);
}
