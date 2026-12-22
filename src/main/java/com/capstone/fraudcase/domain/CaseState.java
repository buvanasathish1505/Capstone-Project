package com.capstone.fraudcase.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum CaseState {
    NEW, ENRICHING, INCOMPLETE, READY_FOR_REVIEW, UNDER_REVIEW, RESOLVED, CLOSED, ERROR;

    private static final Map<CaseState, Set<CaseState>> ALLOWED = Map.of(
            NEW, EnumSet.of(ENRICHING),
            ENRICHING, EnumSet.of(READY_FOR_REVIEW, INCOMPLETE, ERROR),
            INCOMPLETE, EnumSet.of(ENRICHING, CLOSED, UNDER_REVIEW),
            READY_FOR_REVIEW, EnumSet.of(UNDER_REVIEW, ENRICHING),
            UNDER_REVIEW, EnumSet.of(RESOLVED, ENRICHING, INCOMPLETE, CLOSED),
            RESOLVED, EnumSet.of(UNDER_REVIEW),
            CLOSED, EnumSet.of(UNDER_REVIEW),
            ERROR, EnumSet.of(ENRICHING));

    public boolean canTransitionTo(CaseState target) {
        return ALLOWED.getOrDefault(this, Set.of()).contains(target);
    }

    public boolean isTerminal() {
        return this == RESOLVED || this == CLOSED;
    }
}
