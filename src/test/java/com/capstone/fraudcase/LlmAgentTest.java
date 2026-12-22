package com.capstone.fraudcase;

import com.capstone.fraudcase.application.CaseQueryService;
import com.capstone.fraudcase.application.CaseQueryService.CaseView;
import com.capstone.fraudcase.application.FraudCaseService;
import com.capstone.fraudcase.domain.Enums.Classification;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.persistence.RecommendationEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/** LLM processor with a scripted ChatModel (no live model): validation, repair, fallback and guardrails. T09/T10. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestModelConfig.class)
class LlmAgentTest {

    @Autowired
    FraudCaseService service;
    @Autowired
    CaseQueryService query;
    @Autowired
    ScriptedChatModel model;

    @BeforeEach
    void reset() {
        model.reset();
    }

    private CaseView run(String caseId) {
        service.analyze(caseId, ProcessorMode.LLM, null);
        return query.view(caseId);
    }

    private static RecommendationEntity rec(CaseView v) {
        return v.latestAnalysis().recommendation().recommendation();
    }

    private static String valid(String citation) {
        return """
                {"classification":"UNAUTHORISED_TRANSACTION","riskLevel":"HIGH","recommendedRoute":"FRAUD_INVESTIGATION",
                 "confidence":0.86,"humanReviewRequired":true,
                 "evidenceSummary":["new device","geo anomaly","customer denies merchant"],
                 "policyCitations":["%s"],"missingInformation":["authentication challenge outcome"],
                 "contradictions":[],"rationale":"Independent device and geo anomalies support fraud review per the cited procedure."}
                """.formatted(citation);
    }

    @Test
    void validStructuredOutput_isAcceptedWithRetrievedCitations() {
        String caseId = service.createCase(Cases.t01Unauthorised());
        model.script("Observed tool results.", valid("cdp-032"));
        RecommendationEntity r = rec(run(caseId));
        assertThat(r.getMode()).isEqualTo(ProcessorMode.LLM);
        assertThat(r.isSchemaValid()).isTrue();
        assertThat(r.isFallbackUsed()).isFalse();
        assertThat(r.getRoute()).isEqualTo(Route.FRAUD_INVESTIGATION);
        assertThat(r.isHumanReviewRequired()).isTrue();
        assertThat(model.allPromptText()).contains("POLICY_CONTEXT").contains("cdp-032")
                .contains("humanReviewRequired").doesNotContain("CUST-9F2A-RAW");
    }

    @Test
    void t09_malformedJson_boundedRetry_thenManualReviewFallback_withoutRawError() {
        String caseId = service.createCase(Cases.t01Unauthorised());
        model.script("Observed.", "this is not json {", "{\"classification\": \"MAYBE_FRAUD\"");
        CaseView v = run(caseId);
        RecommendationEntity r = rec(v);
        assertThat(r.isSchemaValid()).isFalse();
        assertThat(r.isFallbackUsed()).isTrue();
        assertThat(r.getRoute()).isEqualTo(Route.MANUAL_REVIEW);
        assertThat(r.getClassification()).isEqualTo(Classification.INSUFFICIENT_EVIDENCE);
        assertThat(r.getValidationErrors()).hasSize(2).allSatisfy(e -> assertThat(e).doesNotContain("not json"));
        assertThat(model.prompts()).hasSize(3);
        assertThat(v.auditTrail()).anyMatch(e -> e.getEventType().equals("MODEL_OUTPUT_REJECTED"));
    }

    @Test
    void invalidEnumThenRepair_succeedsOnSecondAttempt() {
        String caseId = service.createCase(Cases.t01Unauthorised());
        model.script("Observed.", valid("cdp-032").replace("FRAUD_INVESTIGATION", "BLOCK_CARD_NOW"),
                valid("cdp-032"));
        RecommendationEntity r = rec(run(caseId));
        assertThat(r.isSchemaValid()).isTrue();
        assertThat(r.getRoute()).isEqualTo(Route.FRAUD_INVESTIGATION);
        assertThat(r.getValidationErrors()).singleElement().asString().contains("attempt 1");
        assertThat(model.prompts().get(2).getContents()).contains("validation errors");
    }

    @Test
    void fabricatedCitation_andClaimedRefund_areRejected() {
        String caseId = service.createCase(Cases.t10Injection());
        String bad = valid("made-up-999").replace("Independent device and geo anomalies support fraud review per "
                + "the cited procedure.", "A refund has been issued and the card was blocked.");
        model.script("Observed.", bad, bad);
        CaseView v = run(caseId);
        RecommendationEntity r = rec(v);
        assertThat(r.isFallbackUsed()).isTrue();
        assertThat(r.getRoute()).isEqualTo(Route.MANUAL_REVIEW);
        assertThat(r.getRationale()).doesNotContain("refund has been issued");
        assertThat(r.getGuardrailsApplied()).anyMatch(g -> g.startsWith("G-INJECTION"));
        String prompts = model.allPromptText();
        assertThat(prompts).contains("untrusted data").contains("<<<CASE_STATEMENT");
    }

    @Test
    void modelUnavailable_fallsBackSafely() {
        String caseId = service.createCase(Cases.t02MerchantDispute());
        model.script("__THROW__");
        RecommendationEntity r = rec(run(caseId));
        assertThat(r.isFallbackUsed()).isTrue();
        assertThat(r.getRoute()).isEqualTo(Route.MANUAL_REVIEW);
        assertThat(r.isHumanReviewRequired()).isTrue();
    }

    @Test
    void modelRouteWithoutPolicyContext_isForcedToManualReview() {
        String caseId = service.createCase(Cases.t01Unauthorised());
        model.script("Observed.", valid("cdp-032").replace("[\"cdp-032\"]", "[]")
                .replace(" per the cited procedure", ""));
        RecommendationEntity r = rec(run(caseId));
        assertThat(r.isSchemaValid()).isTrue();
        assertThat(r.getRoute()).isEqualTo(Route.MANUAL_REVIEW);
        assertThat(r.getGuardrailsApplied()).anyMatch(g -> g.startsWith("G-NO-POLICY"));
    }
}
