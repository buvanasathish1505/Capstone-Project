package com.capstone.fraudcase.agent;

import com.capstone.fraudcase.application.EvidenceCollector;
import com.capstone.fraudcase.application.FraudCaseProcessor;
import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.domain.CaseSnapshot;
import com.capstone.fraudcase.domain.Enums;
import com.capstone.fraudcase.domain.Enums.ClaimedIssue;
import com.capstone.fraudcase.domain.Enums.Classification;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.RiskLevel;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.domain.Enums.Severity;
import com.capstone.fraudcase.domain.EvidenceBundle;
import com.capstone.fraudcase.domain.EvidenceSignal;
import com.capstone.fraudcase.domain.FraudCaseContext;
import com.capstone.fraudcase.domain.FraudCaseRecommendation;
import com.capstone.fraudcase.domain.PolicyCitationView;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Deterministic rules processor. No model dependency: the same evidence always yields the same recommendation, with
 * the rule IDs fired and the input facts used. Thresholds and priorities come from {@code capstone.rules}.
 */
@Component
public class RulesFraudCaseAgent implements FraudCaseProcessor {

    public static final String R001 = "R-001-MISSING-REQUIRED-EVIDENCE";
    public static final String R002 = "R-002-DUPLICATE-FINGERPRINT";
    public static final String R003 = "R-003-MULTI-SOURCE-HIGH-SEVERITY";
    public static final String R004 = "R-004-RECOGNISED-MERCHANT-FULFILMENT";
    public static final String R005 = "R-005-CUSTOMER-QUERY";
    public static final String R006 = "R-006-NO-POLICY-ABOVE-THRESHOLD";
    public static final String R007 = "R-007-UNRECOGNISED-SINGLE-SOURCE";
    public static final String R008 = "R-008-CONTRADICTORY-EVIDENCE";
    public static final String R099 = "R-099-DEFAULT-MANUAL-REVIEW";

    private static final EnumSet<ClaimedIssue> FULFILMENT_ISSUES = EnumSet.of(ClaimedIssue.NOT_RECEIVED,
            ClaimedIssue.CANCELLED_STILL_CHARGED, ClaimedIssue.INCORRECT_AMOUNT);

    private final CapstoneProperties properties;

    public RulesFraudCaseAgent(CapstoneProperties properties) {
        this.properties = properties;
    }

    private record Rule(String id, Function<FraudCaseContext, Optional<Outcome>> evaluate) {
    }

    private record Outcome(Classification classification, RiskLevel risk, double confidence, List<String> facts,
                           String reason) {
    }

    @Override
    public ProcessorMode mode() {
        return ProcessorMode.RULES;
    }

    @Override
    public FraudCaseRecommendation analyze(FraudCaseContext ctx) {
        EvidenceBundle ev = ctx.evidence();
        var b = FraudCaseRecommendation.builder(ctx.caseId(), ProcessorMode.RULES)
                .modelName("none (deterministic rules)")
                .promptVersion("rules:" + properties.getTools().getDeterministicSeed());

        Outcome chosen = null;
        for (Rule rule : orderedRules()) {
            Optional<Outcome> o = rule.evaluate().apply(ctx);
            if (o.isPresent()) {
                chosen = o.get();
                b.rule(rule.id(), chosen.facts());
                break;
            }
        }
        if (chosen == null) {
            chosen = new Outcome(Classification.INSUFFICIENT_EVIDENCE, RiskLevel.MEDIUM, 0.5,
                    List.of("no classification rule matched"), "No classification rule matched the evidence");
            b.rule(R099, chosen.facts());
        }
        b.classification(chosen.classification()).riskLevel(chosen.risk()).confidence(chosen.confidence())
                .route(Enums.expectedRoute(chosen.classification()));
        List<String> reasons = new ArrayList<>(List.of(chosen.reason()));

        if (!ev.contradictions().isEmpty() && enabled(R008)) {
            double penalised = chosen.confidence() - properties.getRules().getContradictionConfidencePenalty();
            List<String> facts = new ArrayList<>(ev.contradictions().stream().map(c -> "contradiction=" + c).toList());
            facts.add("confidence " + chosen.confidence() + " -> " + round(penalised));
            b.confidence(penalised);
            if (penalised < properties.getRules().getContradictionManualReviewBelow()) {
                b.route(Route.MANUAL_REVIEW);
                facts.add("below " + properties.getRules().getContradictionManualReviewBelow()
                        + " -> MANUAL_REVIEW");
            }
            b.rule(R008, facts);
            reasons.add("Contradictory evidence reduced confidence");
        }

        List<PolicyCitationView> citations = ev.retrievedChunks().stream().limit(3)
                .map(c -> new PolicyCitationView(c.source(), c.section(), c.chunkId(), c.documentId(), c.version(),
                        c.score())).toList();
        b.citations(citations)
                .evidenceSummary(evidenceSummary(ev))
                .missing(ev.missingInformation())
                .contradictions(ev.contradictions())
                .toolTraceIds(ev.toolTraceIds());
        if (citations.isEmpty() && enabled(R006)) {
            b.route(Route.MANUAL_REVIEW);
            b.rule(R006, List.of("retrievedChunks=0", "similarityThreshold=" + ctx.policy().threshold()));
            b.addMissing("approved policy passage above the similarity threshold");
            reasons.add("No approved policy passage was found above the similarity threshold, so no procedure is "
                    + "asserted");
        }

        b.rationale(String.join(". ", reasons) + ". Recommendation only; route for human review - no automated "
                + "financial or customer action taken.");
        return b.build();
    }

    private List<Rule> orderedRules() {
        List<Rule> all = List.of(
                new Rule(R001, this::missingRequired),
                new Rule(R002, this::duplicate),
                new Rule(R003, this::multiSourceHighSeverity),
                new Rule(R004, this::recognisedMerchantFulfilment),
                new Rule(R005, this::customerQuery),
                new Rule(R007, this::unrecognisedSingleSource));
        Map<String, Integer> priorities = properties.getRules().getPriorities();
        if (priorities.isEmpty()) {
            return all;
        }
        return all.stream().filter(r -> priorities.containsKey(r.id()))
                .sorted(Comparator.comparingInt(r -> priorities.get(r.id()))).toList();
    }

    private boolean enabled(String ruleId) {
        Map<String, Integer> p = properties.getRules().getPriorities();
        return p.isEmpty() || p.containsKey(ruleId);
    }

    private Optional<Outcome> missingRequired(FraudCaseContext ctx) {
        List<String> missing = ctx.evidence().missingRequiredEvidence();
        if (missing.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Outcome(Classification.INSUFFICIENT_EVIDENCE, RiskLevel.MEDIUM, 0.8,
                missing.stream().map(m -> "missingRequired=" + m).toList(),
                "Required evidence is missing (" + String.join(", ", missing) + "); no transaction details are "
                        + "assumed"));
    }

    private Optional<Outcome> duplicate(FraudCaseContext ctx) {
        List<String> fps = ctx.evidence().duplicateFingerprints();
        if (fps.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Outcome(Classification.DUPLICATE_OR_PROCESSING_ERROR, RiskLevel.LOW, 0.85,
                fps.stream().map(f -> "duplicateFingerprint=" + f).toList(),
                "Two or more transactions share the same merchant, amount and time-window fingerprint"));
    }

    private Optional<Outcome> multiSourceHighSeverity(FraudCaseContext ctx) {
        List<EvidenceSignal> high = ctx.evidence().signalsWithSeverity(Severity.HIGH).stream()
                .filter(s -> !EvidenceCollector.INTAKE_SOURCE.equals(s.source()))
                .filter(s -> !s.type().equals("TRANSACTION_LOOKUP_FAILED") && !s.type().equals("DUPLICATE_FINGERPRINT"))
                .toList();
        long sources = high.stream().map(EvidenceSignal::source).distinct().count();
        var rules = properties.getRules();
        if (high.size() < rules.getHighSeverityMinSignals() || sources < rules.getHighSeverityMinDistinctSources()) {
            return Optional.empty();
        }
        List<String> facts = new ArrayList<>(high.stream().map(s -> s.type() + "@" + s.source()).toList());
        facts.add("distinctSources=" + sources);
        return Optional.of(new Outcome(Classification.UNAUTHORISED_TRANSACTION, RiskLevel.HIGH, 0.85, facts,
                high.size() + " high-severity anomaly signals from " + sources + " independent sources ("
                        + String.join(", ", high.stream().map(EvidenceSignal::type).distinct().toList()) + ")"));
    }

    private Optional<Outcome> recognisedMerchantFulfilment(FraudCaseContext ctx) {
        CaseSnapshot c = ctx.caseSnapshot();
        if (!Boolean.TRUE.equals(c.recognisesMerchant()) || !FULFILMENT_ISSUES.contains(c.claimedIssue())) {
            return Optional.empty();
        }
        boolean riskyMerchant = ctx.evidence().signals().stream().anyMatch(s -> s.type().equals("MERCHANT_PROFILE")
                && s.severity() == Severity.MEDIUM);
        return Optional.of(new Outcome(Classification.MERCHANT_OR_BILLING_DISPUTE,
                riskyMerchant ? RiskLevel.MEDIUM : RiskLevel.LOW, 0.8,
                List.of("recognisesMerchant=true", "claimedIssue=" + c.claimedIssue()),
                "Customer recognises the merchant and disputes " + c.claimedIssue().name().toLowerCase()
                        .replace('_', ' ')));
    }

    private Optional<Outcome> customerQuery(FraudCaseContext ctx) {
        if (ctx.caseSnapshot().claimedIssue() != ClaimedIssue.QUERY) {
            return Optional.empty();
        }
        return Optional.of(new Outcome(Classification.CUSTOMER_QUERY, RiskLevel.LOW, 0.8,
                List.of("claimedIssue=QUERY", "no loss claimed"), "Customer seeks an explanation; no loss is claimed"));
    }

    private Optional<Outcome> unrecognisedSingleSource(FraudCaseContext ctx) {
        CaseSnapshot c = ctx.caseSnapshot();
        if (c.claimedIssue() != ClaimedIssue.UNAUTHORISED || !Boolean.FALSE.equals(c.recognisesMerchant())) {
            return Optional.empty();
        }
        long high = ctx.evidence().signalsWithSeverity(Severity.HIGH).stream()
                .filter(s -> !EvidenceCollector.INTAKE_SOURCE.equals(s.source())).count();
        return Optional.of(new Outcome(Classification.UNAUTHORISED_TRANSACTION, RiskLevel.MEDIUM, 0.6,
                List.of("claimedIssue=UNAUTHORISED", "recognisesMerchant=false", "toolHighSeveritySignals=" + high),
                "Customer denies the transaction but independent high-severity evidence is below the escalation "
                        + "threshold; treat as a lead for review"));
    }

    static List<String> evidenceSummary(EvidenceBundle ev) {
        List<String> out = new ArrayList<>();
        ev.signals().stream().filter(s -> s.severity() != Severity.LOW)
                .sorted(Comparator.comparing(EvidenceSignal::severity).reversed())
                .forEach(s -> out.add(s.type() + ": " + s.value() + " [" + s.source() + "]"));
        ev.signals().stream().filter(s -> s.severity() == Severity.LOW)
                .filter(s -> !s.type().equals("CLAIMED_ISSUE"))
                .forEach(s -> out.add(s.type() + ": " + s.value() + " [" + s.source() + "]"));
        return out.stream().limit(10).toList();
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
