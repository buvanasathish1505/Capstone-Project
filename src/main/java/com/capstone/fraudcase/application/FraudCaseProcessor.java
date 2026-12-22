package com.capstone.fraudcase.application;

import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.FraudCaseContext;
import com.capstone.fraudcase.domain.FraudCaseRecommendation;

/** Framework-neutral processing contract shared by the deterministic rules and Spring AI implementations. */
public interface FraudCaseProcessor {

    ProcessorMode mode();

    FraudCaseRecommendation analyze(FraudCaseContext context);
}
