package com.capstone.fraudcase;

import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.config.SafetyConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.time.Clock;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiAndSafetyTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    @Test
    void endToEnd_createAnalyseIdempotentReviewOverHttp() throws Exception {
        String body = mvc.perform(post("/api/cases").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Cases.t01Unauthorised())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fraudCase.state").value("NEW"))
                .andExpect(jsonPath("$.fraudCase.caseId").exists())
                .andReturn().getResponse().getContentAsString();
        String caseId = json.readTree(body).at("/fraudCase/caseId").asText();

        String first = mvc.perform(post("/api/cases/" + caseId + "/analyze").header("Idempotency-Key", "k-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"RULES\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.latestAnalysis.recommendation.recommendation.humanReviewRequired").value(true))
                .andReturn().getResponse().getHeader("X-Recommendation-Id");
        mvc.perform(post("/api/cases/" + caseId + "/analyze").header("Idempotency-Key", "k-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"RULES\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Recommendation-Id", first))
                .andExpect(header().string("X-Idempotent-Replay", "true"));

        mvc.perform(post("/api/cases/" + caseId + "/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewer\":\"investigator.a\",\"disposition\":\"ACCEPT_RECOMMENDATION\","
                                + "\"reason\":\"Evidence reviewed\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("RESOLVED"));
        mvc.perform(get("/api/cases/" + caseId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews.length()").value(1))
                .andExpect(jsonPath("$.blockedAutomaticActions.length()").value(5));
        mvc.perform(get("/api/audit/verify")).andExpect(jsonPath("$.chainValid").value(true));
    }

    @Test
    void invalidIntake_returnsStableValidationErrors() throws Exception {
        String bad = json.writeValueAsString(Cases.t01Unauthorised()).replace("CUST-9F2A", "John Smith")
                .replace("249.90", "-5");
        mvc.perform(post("/api/cases").contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.length()").value(2));
        String dup = json.writeValueAsString(Cases.t01Unauthorised()).replace("TXN-802", "TXN-801");
        mvc.perform(post("/api/cases").contentType(MediaType.APPLICATION_JSON).content(dup))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/cases").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Cases.t01Unauthorised()).replace("CALL_CENTRE", "FAX")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mvc.perform(get("/api/cases/CASE-NOPE")).andExpect(status().isNotFound());
    }

    @Test
    void knowledgeSearchAndHealthEndpoints() throws Exception {
        mvc.perform(get("/api/knowledge/search").param("q", "unrecognised card-not-present transaction"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.chunks[0].chunkId").exists())
                .andExpect(jsonPath("$.chunks[0].source").exists());
        mvc.perform(post("/api/knowledge/ingest")).andExpect(status().isOk())
                .andExpect(jsonPath("$.documents").value(6));
        mvc.perform(get("/actuator/health")).andExpect(jsonPath("$.components.knowledgeIndex.status").value("UP"))
                .andExpect(jsonPath("$.components.auditChain.status").value("UP"));
    }

    @Test
    void noFinancialOrCustomerActionEndpointsExist() {
        var forbidden = java.util.regex.Pattern.compile("refund|credit|block|freeze|transfer|payout|reverse|report"
                + "|contact|notify|email|sms|chargeback", java.util.regex.Pattern.CASE_INSENSITIVE);
        assertThat(mappings.getHandlerMethods().keySet()).allSatisfy(info ->
                assertThat(info.getPatternValues()).noneMatch(p -> forbidden.matcher(p).find()));
    }

    @Test
    void enablingOutOfScopeActions_failsStartup() {
        for (Map.Entry<String, Runnable> e : Map.<String, Runnable>of(
                "financial", () -> {
                    CapstoneProperties p = new CapstoneProperties();
                    p.getSafety().setAllowFinancialActions(true);
                    new SafetyConfig(p, null, Clock.systemUTC());
                },
                "contact", () -> {
                    CapstoneProperties p = new CapstoneProperties();
                    p.getSafety().setAllowCustomerContact(true);
                    new SafetyConfig(p, null, Clock.systemUTC());
                },
                "review", () -> {
                    CapstoneProperties p = new CapstoneProperties();
                    p.setHumanReviewRequired(false);
                    new SafetyConfig(p, null, Clock.systemUTC());
                }).entrySet()) {
            assertThatThrownBy(e.getValue()::run).as(e.getKey()).isInstanceOf(IllegalStateException.class);
        }
    }
}
