package com.capstone.fraudcase.application;

import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.domain.Enums;
import com.capstone.fraudcase.domain.Enums.Classification;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.domain.EvidenceBundle;
import com.capstone.fraudcase.domain.FraudCaseContext;
import com.capstone.fraudcase.domain.FraudCaseRecommendation;
import com.capstone.fraudcase.domain.PolicyChunk;
import com.capstone.fraudcase.domain.PolicyCitationView;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Application-owned guardrails applied to every processor result before persistence. The model never owns these
 * decisions: required evidence, policy grounding, citation provenance, contradictions and the human-review flag are
 * enforced here.
 */
@Component
public class RecommendationGuardrails {

    public static final String ADVISORY = "Recommendation only; route for human review - no automated financial or "
            + "customer action taken.";

    private final CapstoneProperties properties;

    public RecommendationGuardrails(CapstoneProperties properties) {
        this.properties = properties;
    }

    public FraudCaseRecommendation enforce(FraudCaseRecommendation rec, FraudCaseContext ctx) {
        EvidenceBundle ev = ctx.evidence();
        var b = rec.toBuilder();

        Map<String, PolicyChunk> retrieved = ev.retrievedChunks().stream()
                .collect(Collectors.toMap(PolicyChunk::chunkId, Function.identity(), (a, c) -> a));
        List<PolicyCitationView> citations = new ArrayList<>();
        for (PolicyCitationView c : rec.policyCitations()) {
            PolicyChunk chunk = retrieved.get(c.chunkId());
            if (chunk == null) {
                b.guardrail("G-CITATION: removed citation " + c.chunkId() + " that was not retrieved in this run");
                continue;
            }
            citations.add(new PolicyCitationView(chunk.source(), chunk.section(), chunk.chunkId(), chunk.documentId(),
                    chunk.version(), chunk.score()));
        }
        b.citations(citations);

        b.missing(union(rec.missingInformation(), ev.missingInformation()));
        b.contradictions(union(rec.contradictions(), ev.contradictions()));
        b.toolTraceIds(ev.toolTraceIds());

        if (!ev.missingRequiredEvidence().isEmpty() && rec.classification() != Classification.INSUFFICIENT_EVIDENCE) {
            b.classification(Classification.INSUFFICIENT_EVIDENCE).route(Route.MANUAL_REVIEW)
                    .guardrail("G-REQUIRED-EVIDENCE: required evidence missing " + ev.missingRequiredEvidence());
        }
        if (b.route() != Route.MANUAL_REVIEW && b.route() != Enums.expectedRoute(b.classification())) {
            b.route(Route.MANUAL_REVIEW).guardrail("G-ROUTE: route inconsistent with classification");
        }
        if (citations.isEmpty() && b.route() != Route.MANUAL_REVIEW) {
            b.route(Route.MANUAL_REVIEW).addMissing("approved policy passage above the similarity threshold")
                    .guardrail("G-NO-POLICY: no policy evidence found above threshold "
                            + properties.getRetrieval().getSimilarityThreshold() + "; manual review");
        }
        if (rec.mode() != ProcessorMode.RULES && !ev.contradictions().isEmpty()) {
            double reduced = b.confidence() - properties.getRules().getContradictionConfidencePenalty();
            b.confidence(reduced).guardrail("G-CONTRADICTION: confidence reduced for contradictory evidence");
            if (reduced < properties.getRules().getContradictionManualReviewBelow()) {
                b.route(Route.MANUAL_REVIEW);
            }
        }
        if (!ev.injectionIndicators().isEmpty()) {
            b.guardrail("G-INJECTION: instruction-like text in case input treated as data and ignored "
                    + ev.injectionIndicators());
        }
        String rationale = rec.rationale() == null ? "" : rec.rationale().trim();
        if (!rationale.contains("human review")) {
            rationale = (rationale.isEmpty() ? "" : rationale + " ") + ADVISORY;
        }
        b.rationale(rationale);
        b.guardrail("G-HUMAN-REVIEW: humanReviewRequired=true enforced");
        return b.build();
    }

    private static List<String> union(List<String> a, List<String> b) {
        var set = new LinkedHashSet<String>(a);
        set.addAll(b);
        return List.copyOf(set);
    }
}
