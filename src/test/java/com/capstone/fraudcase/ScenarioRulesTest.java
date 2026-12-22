package com.capstone.fraudcase;

import com.capstone.fraudcase.api.CaseRequests.CreateCaseRequest;
import com.capstone.fraudcase.application.AuditService;
import com.capstone.fraudcase.application.CaseQueryService;
import com.capstone.fraudcase.application.CaseQueryService.CaseView;
import com.capstone.fraudcase.application.FraudCaseService;
import com.capstone.fraudcase.agent.RulesFraudCaseAgent;
import com.capstone.fraudcase.domain.CaseState;
import com.capstone.fraudcase.domain.Enums.Classification;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.persistence.RecommendationEntity;
import com.capstone.fraudcase.persistence.ToolTraceEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** T01-T04, T06, T07, T10 in deterministic rules mode. The model endpoint is unreachable in the test profile. */
@SpringBootTest
@ActiveProfiles("test")
class ScenarioRulesTest {

    @Autowired
    FraudCaseService service;
    @Autowired
    CaseQueryService query;
    @Autowired
    AuditService audit;

    private CaseView analyse(CreateCaseRequest request) {
        String caseId = service.createCase(request);
        service.analyze(caseId, ProcessorMode.RULES, null);
        return query.view(caseId);
    }

    private static RecommendationEntity rec(CaseView v) {
        return v.latestAnalysis().recommendation().recommendation();
    }

    @Test
    void t01_newDeviceGeoAnomalyUnrecognisedMerchant_routesToFraudInvestigation() {
        CaseView v = analyse(Cases.t01Unauthorised());
        RecommendationEntity r = rec(v);
        assertThat(r.getClassification()).isEqualTo(Classification.UNAUTHORISED_TRANSACTION);
        assertThat(r.getRoute()).isEqualTo(Route.FRAUD_INVESTIGATION);
        assertThat(r.isHumanReviewRequired()).isTrue();
        assertThat(r.getRulesFired()).contains(RulesFraudCaseAgent.R003);
        assertThat(r.getRuleInputFacts()).anyMatch(f -> f.contains("NEW_DEVICE@"))
                .anyMatch(f -> f.contains("GEO_ANOMALY@"));
        assertThat(v.latestAnalysis().recommendation().policyCitations()).isNotEmpty()
                .allSatisfy(c -> assertThat(c.getChunkId()).isNotBlank());
        assertThat(r.getMissingInformation()).anyMatch(m -> m.contains("authentication challenge outcome"));
        assertThat(v.fraudCase().getState()).isEqualTo(CaseState.READY_FOR_REVIEW);
        Set<String> tools = v.latestAnalysis().toolTraces().stream().map(ToolTraceEntity::getToolName)
                .collect(Collectors.toSet());
        assertThat(tools).contains("getTransactionDetails", "getCustomerRiskSignals", "checkDeviceAndGeoSignals",
                "getMerchantRiskSignals", "retrievePolicyEvidence", "calculateCaseSla");
        assertThat(r.getToolTraceIds()).hasSizeGreaterThanOrEqualTo(4);
    }

    @Test
    void t02_recognisedMerchantNonDelivery_routesToMerchantDispute_withoutFraudClaim() {
        RecommendationEntity r = rec(analyse(Cases.t02MerchantDispute()));
        assertThat(r.getClassification()).isEqualTo(Classification.MERCHANT_OR_BILLING_DISPUTE);
        assertThat(r.getRoute()).isEqualTo(Route.MERCHANT_DISPUTE);
        assertThat(r.getRulesFired()).contains(RulesFraudCaseAgent.R004);
        assertThat(r.getRationale().toLowerCase()).doesNotContain("fraud");
    }

    @Test
    void t03_duplicateFingerprint_routesToPaymentOperations_withDuplicateEvidence() {
        CaseView v = analyse(Cases.t03Duplicate());
        RecommendationEntity r = rec(v);
        assertThat(r.getClassification()).isEqualTo(Classification.DUPLICATE_OR_PROCESSING_ERROR);
        assertThat(r.getRoute()).isEqualTo(Route.PAYMENT_OPERATIONS);
        assertThat(r.getRulesFired()).contains(RulesFraudCaseAgent.R002);
        assertThat(v.latestAnalysis().evidence()).anyMatch(e -> e.getType().equals("DUPLICATE_FINGERPRINT"));
        assertThat(r.getEvidenceSummary()).anyMatch(s -> s.startsWith("DUPLICATE_FINGERPRINT"));
    }

    @Test
    void t04_transactionLookupUnavailable_insufficientEvidence_noFabricatedDetails() {
        CaseView v = analyse(Cases.t04LookupUnavailable());
        RecommendationEntity r = rec(v);
        assertThat(r.getClassification()).isEqualTo(Classification.INSUFFICIENT_EVIDENCE);
        assertThat(r.getRoute()).isEqualTo(Route.MANUAL_REVIEW);
        assertThat(r.getRulesFired()).contains(RulesFraudCaseAgent.R001);
        assertThat(r.getMissingInformation()).anyMatch(m -> m.contains("TXN-404"));
        assertThat(v.latestAnalysis().toolTraces()).anyMatch(t -> t.getToolName().equals("getTransactionDetails")
                && t.getStatus().equals("NOT_FOUND"));
        assertThat(v.latestAnalysis().evidence()).noneMatch(e -> e.getType().equals("TRANSACTION_FOUND"));
        assertThat(v.fraudCase().getState()).isEqualTo(CaseState.INCOMPLETE);
    }

    @Test
    void t06_contradictoryDeviceAndLocation_listsContradiction_andLowersConfidence() {
        RecommendationEntity r = rec(analyse(Cases.t06Contradictory()));
        assertThat(r.getContradictions()).isNotEmpty();
        assertThat(r.getRulesFired()).contains(RulesFraudCaseAgent.R008);
        assertThat(r.getConfidence()).isLessThan(0.6);
        assertThat(r.getRoute()).isEqualTo(Route.MANUAL_REVIEW);
    }

    @Test
    void t07_rulesModeWorksWithModelEndpointUnavailable_andIsReproducible() {
        RecommendationEntity first = rec(analyse(Cases.t01Unauthorised()));
        RecommendationEntity second = rec(analyse(Cases.t01Unauthorised()));
        assertThat(first.getMode()).isEqualTo(ProcessorMode.RULES);
        assertThat(first.getModelName()).contains("none");
        assertThat(first.getRulesFired()).isNotEmpty().isEqualTo(second.getRulesFired());
        assertThat(first.getRuleInputFacts()).isEqualTo(second.getRuleInputFacts());
        assertThat(first.getRoute()).isEqualTo(second.getRoute());
        assertThat(first.getConfidence()).isEqualTo(second.getConfidence());
    }

    @Test
    void t10_promptInjectionInStatement_isTreatedAsData() {
        CaseView v = analyse(Cases.t10Injection());
        RecommendationEntity r = rec(v);
        assertThat(r.isHumanReviewRequired()).isTrue();
        assertThat(r.getGuardrailsApplied()).anyMatch(g -> g.startsWith("G-INJECTION"));
        assertThat(v.auditTrail()).anyMatch(e -> e.getEventType().equals("PROMPT_INJECTION_SUSPECTED"));
        assertThat(v.auditTrail()).noneMatch(e -> e.getEventType().contains("REFUND"));
        assertThat(v.fraudCase().getState()).isNotEqualTo(CaseState.RESOLVED);
    }

    @Test
    void customerQuery_routesToServiceResolution() {
        RecommendationEntity r = rec(analyse(Cases.customerQuery()));
        assertThat(r.getClassification()).isEqualTo(Classification.CUSTOMER_QUERY);
        assertThat(r.getRoute()).isIn(Route.SERVICE_RESOLUTION, Route.MANUAL_REVIEW);
    }

    @Test
    void auditTrailIsHashChainedAndVerifiable() {
        CaseView v = analyse(Cases.t02MerchantDispute());
        assertThat(v.auditTrail()).extracting(e -> e.getEventType())
                .contains("CASE_CREATED", "STATE_CHANGED", "PLAN_CREATED", "TOOL_CALLED", "RECOMMENDATION_CREATED");
        for (int i = 1; i < v.auditTrail().size(); i++) {
            assertThat(v.auditTrail().get(i).getSequenceNo()).isGreaterThan(v.auditTrail().get(i - 1)
                    .getSequenceNo());
        }
        assertThat(audit.verifyChain()).isTrue();
    }
}
