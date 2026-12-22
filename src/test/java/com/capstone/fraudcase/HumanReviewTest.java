package com.capstone.fraudcase;

import com.capstone.fraudcase.api.CaseRequests.ReviewRequest;
import com.capstone.fraudcase.application.CaseQueryService;
import com.capstone.fraudcase.application.FraudCaseService;
import com.capstone.fraudcase.domain.CaseState;
import com.capstone.fraudcase.domain.Enums.Disposition;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.api.ApiExceptions.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** T12: reviewer changes the route; the original recommendation is preserved. */
@SpringBootTest
@ActiveProfiles("test")
class HumanReviewTest {

    @Autowired
    FraudCaseService service;
    @Autowired
    CaseQueryService query;

    @Test
    void t12_overrideRoute_preservesOriginalRecommendation_andIsAudited() {
        String caseId = service.createCase(Cases.t02MerchantDispute());
        service.analyze(caseId, ProcessorMode.RULES, null);
        var before = query.view(caseId).latestAnalysis().recommendation().recommendation();

        var outcome = service.review(caseId, new ReviewRequest("investigator.a", Disposition.OVERRIDE_ROUTE,
                Route.FRAUD_INVESTIGATION, "Merchant evidence suggests account takeover", "synthetic note"));

        var after = query.view(caseId);
        var original = after.latestAnalysis().recommendation().recommendation();
        assertThat(outcome.recommendedRoute()).isEqualTo(Route.MERCHANT_DISPUTE);
        assertThat(outcome.finalRoute()).isEqualTo(Route.FRAUD_INVESTIGATION);
        assertThat(original.getRecommendationId()).isEqualTo(before.getRecommendationId());
        assertThat(original.getRoute()).isEqualTo(Route.MERCHANT_DISPUTE);
        assertThat(after.reviews()).singleElement().satisfies(r -> {
            assertThat(r.getRecommendedRoute()).isEqualTo(Route.MERCHANT_DISPUTE);
            assertThat(r.getFinalRoute()).isEqualTo(Route.FRAUD_INVESTIGATION);
            assertThat(r.getRecommendationId()).isEqualTo(before.getRecommendationId());
        });
        assertThat(after.fraudCase().getState()).isEqualTo(CaseState.RESOLVED);
        assertThat(after.auditTrail()).anyMatch(e -> e.getEventType().equals("HUMAN_REVIEW_RECORDED")
                && e.getSummary().contains("preserved"));
    }

    @Test
    void reviewBeforeAnalysis_isRejected_andOverrideNeedsRoute() {
        String caseId = service.createCase(Cases.t02MerchantDispute());
        assertThatThrownBy(() -> service.review(caseId, new ReviewRequest("investigator.a",
                Disposition.ACCEPT_RECOMMENDATION, null, "ok", null))).isInstanceOf(ApiException.class);
        service.analyze(caseId, ProcessorMode.RULES, null);
        assertThatThrownBy(() -> service.review(caseId, new ReviewRequest("investigator.a",
                Disposition.OVERRIDE_ROUTE, null, "no route", null))).isInstanceOf(ApiException.class);
    }

    @Test
    void requestMoreInformation_movesCaseToIncomplete() {
        String caseId = service.createCase(Cases.t01Unauthorised());
        service.analyze(caseId, ProcessorMode.RULES, null);
        var outcome = service.review(caseId, new ReviewRequest("investigator.b",
                Disposition.REQUEST_MORE_INFORMATION, null, "Need authentication outcome", null));
        assertThat(outcome.state()).isEqualTo(CaseState.INCOMPLETE);
    }
}
