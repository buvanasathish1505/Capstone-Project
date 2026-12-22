package com.capstone.fraudcase.persistence;

import com.capstone.fraudcase.domain.CaseState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FraudCaseRepository extends JpaRepository<FraudCaseEntity, String> {
    List<FraudCaseEntity> findTop50ByOrderByCreatedAtDesc();

    List<FraudCaseEntity> findByState(CaseState state);
}
