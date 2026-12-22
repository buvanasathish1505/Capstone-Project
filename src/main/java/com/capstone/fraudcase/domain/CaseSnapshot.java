package com.capstone.fraudcase.domain;

import com.capstone.fraudcase.domain.Enums.AccountAgeBand;
import com.capstone.fraudcase.domain.Enums.ClaimedIssue;
import com.capstone.fraudcase.domain.Enums.ContactOutcome;
import com.capstone.fraudcase.domain.Enums.IntakeChannel;
import com.capstone.fraudcase.domain.Enums.TransactionChannel;
import com.capstone.fraudcase.domain.Enums.TransactionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Immutable, masked view of a validated case intake. */
public record CaseSnapshot(
        String caseId,
        CaseState state,
        IntakeChannel channel,
        Instant reportedAt,
        String statement,
        String customerRef,
        AccountAgeBand accountAgeBand,
        Boolean customerPresent,
        Boolean recognisesMerchant,
        Boolean cardPossession,
        ClaimedIssue claimedIssue,
        ContactOutcome contactOutcome,
        String claimNote,
        boolean consentToInvestigate,
        int attachmentCount,
        List<TransactionSnapshot> transactions) {

    public record TransactionSnapshot(String transactionId, Instant timestamp, BigDecimal amount, String currency,
                                      String merchant, TransactionChannel channel, TransactionStatus status) {
    }

    public BigDecimal totalDisputedAmount() {
        return transactions.stream().map(TransactionSnapshot::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
