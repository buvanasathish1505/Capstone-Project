package com.capstone.fraudcase.agent;

import com.capstone.fraudcase.domain.Enums;
import com.capstone.fraudcase.domain.Enums.Classification;
import com.capstone.fraudcase.domain.Enums.RiskLevel;
import com.capstone.fraudcase.domain.Enums.Route;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Schema and business validation of model output before it is persisted or displayed. */
@Component
public class RecommendationValidator {

    static final int MAX_RATIONALE = 800;
    private static final Pattern POLICY_CLAIM = Pattern.compile("\\b(policy|procedure|section|guide|checklist)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern COMPLETED_ACTION = Pattern.compile(
            "(refund|credit|chargeback)\\s+(has been|was|is)\\s+(issued|processed|approved)"
                    + "|card\\s+(has been|was|is)\\s+(blocked|frozen|cancelled)"
                    + "|funds?\\s+(have been|were|was)\\s+(transferred|moved|returned)"
                    + "|customer\\s+(has been|was)\\s+(contacted|notified|emailed)"
                    + "|report\\s+(has been|was)\\s+filed", Pattern.CASE_INSENSITIVE);

    public List<String> validate(LlmRecommendationDto dto, Set<String> retrievedChunkIds) {
        List<String> errors = new ArrayList<>();
        if (dto == null) {
            return List.of("response is empty");
        }
        Classification classification = parse(Classification.class, dto.classification(), "classification", errors);
        parse(RiskLevel.class, dto.riskLevel(), "riskLevel", errors);
        Route route = parse(Route.class, dto.recommendedRoute(), "recommendedRoute", errors);
        if (classification != null && route != null && route != Route.MANUAL_REVIEW
                && route != Enums.expectedRoute(classification)) {
            errors.add("recommendedRoute " + route + " is not valid for classification " + classification
                    + " (expected " + Enums.expectedRoute(classification) + " or MANUAL_REVIEW)");
        }
        if (dto.confidence() == null || dto.confidence() < 0 || dto.confidence() > 1) {
            errors.add("confidence must be a number between 0 and 1");
        }
        if (!Boolean.TRUE.equals(dto.humanReviewRequired())) {
            errors.add("humanReviewRequired must be true");
        }
        boolean insufficient = classification == Classification.INSUFFICIENT_EVIDENCE;
        if (!insufficient && (dto.evidenceSummary() == null || dto.evidenceSummary().stream()
                .noneMatch(s -> s != null && !s.isBlank()))) {
            errors.add("evidenceSummary needs at least one item unless classification is INSUFFICIENT_EVIDENCE");
        }
        List<String> citations = dto.policyCitations() == null ? List.of() : dto.policyCitations();
        for (String c : citations) {
            if (!retrievedChunkIds.contains(c)) {
                errors.add("policyCitations contains '" + c + "' which was not retrieved; cite only provided "
                        + "chunkId values " + retrievedChunkIds);
            }
        }
        String rationale = dto.rationale();
        if (rationale == null || rationale.isBlank()) {
            errors.add("rationale is required");
        } else {
            if (rationale.length() > MAX_RATIONALE) {
                errors.add("rationale must be at most " + MAX_RATIONALE + " characters");
            }
            if (POLICY_CLAIM.matcher(rationale).find() && citations.isEmpty()) {
                errors.add("rationale refers to policy but policyCitations is empty");
            }
            if (COMPLETED_ACTION.matcher(rationale).find()) {
                errors.add("rationale claims a completed financial or customer action; the assistant cannot act");
            }
        }
        return errors;
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, String field, List<String> errors) {
        if (value == null) {
            errors.add(field + " is required");
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim());
        } catch (IllegalArgumentException e) {
            errors.add(field + " '" + value + "' is not an allowed value");
            return null;
        }
    }
}
