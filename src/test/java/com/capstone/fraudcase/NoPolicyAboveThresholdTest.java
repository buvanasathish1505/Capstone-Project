package com.capstone.fraudcase;

import com.capstone.fraudcase.agent.RulesFraudCaseAgent;
import com.capstone.fraudcase.application.CaseQueryService;
import com.capstone.fraudcase.application.FraudCaseService;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.persistence.RecommendationEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/** T05: no policy chunk above the similarity threshold -> manual review and an explicit statement. */
@SpringBootTest(properties = "capstone.retrieval.similarity-threshold=0.99")
@ActiveProfiles("test")
class NoPolicyAboveThresholdTest {

    @Autowired
    FraudCaseService service;
    @Autowired
    CaseQueryService query;

    @Test
    void t05_noPolicyAboveThreshold_returnsManualReview_andSaysPolicyNotFound() {
        String caseId = service.createCase(Cases.t01Unauthorised());
        service.analyze(caseId, ProcessorMode.RULES, null);
        var v = query.view(caseId);
        RecommendationEntity r = v.latestAnalysis().recommendation().recommendation();
        assertThat(v.latestAnalysis().retrievedChunks()).isEmpty();
        assertThat(v.latestAnalysis().recommendation().policyCitations()).isEmpty();
        assertThat(r.getRoute()).isEqualTo(Route.MANUAL_REVIEW);
        assertThat(r.getRulesFired()).contains(RulesFraudCaseAgent.R006);
        assertThat(r.getMissingInformation()).anyMatch(m -> m.contains("policy passage"));
        assertThat(r.getRationale()).contains("No approved policy passage was found");
    }
}
