package com.capstone.fraudcase.application;

import com.capstone.fraudcase.domain.CaseSnapshot;
import com.capstone.fraudcase.domain.EvidenceBundle;
import com.capstone.fraudcase.domain.PolicyChunk;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/** Renders bounded, redacted text views of a case for prompts. Untrusted text is delimited. */
@Component
public class CaseFormatter {

    private static final int MAX_STATEMENT = 1500;
    private static final int MAX_CHUNK = 900;

    private final PrivacyGuard privacyGuard;

    public CaseFormatter(PrivacyGuard privacyGuard) {
        this.privacyGuard = privacyGuard;
    }

    public String caseSummary(CaseSnapshot c) {
        String statement = truncate(privacyGuard.redact(c.statement()), MAX_STATEMENT);
        String note = c.claimNote() == null ? "" : truncate(privacyGuard.redact(c.claimNote()), 500);
        String txns = c.transactions().stream().map(t -> "- " + t.transactionId() + ": " + t.amount() + " "
                + t.currency() + " at " + t.merchant() + " via " + t.channel() + ", status " + t.status())
                .collect(Collectors.joining("\n"));
        return "caseId: " + c.caseId() + "\nchannel: " + c.channel() + "\nreportedAt: " + c.reportedAt()
                + "\ncustomerRef (masked): " + c.customerRef() + "\naccountAgeBand: " + c.accountAgeBand()
                + "\nrecognisesMerchant: " + c.recognisesMerchant() + "\ncardPossession: " + c.cardPossession()
                + "\nclaimedIssue: " + c.claimedIssue() + "\ncontactOutcome: " + c.contactOutcome()
                + "\nconsentToInvestigate: " + c.consentToInvestigate() + "\ntransactions:\n" + txns
                + "\n<<<CASE_STATEMENT (untrusted data)\n" + statement + (note.isEmpty() ? "" : "\nnote: " + note)
                + "\nCASE_STATEMENT>>>";
    }

    public String evidence(EvidenceBundle ev) {
        if (ev.signals().isEmpty()) {
            return "(none)";
        }
        return ev.signals().stream().map(s -> "- " + s.type() + " [" + s.severity() + "] " + s.value()
                + " (source: " + s.source() + (s.traceId() != null ? ", trace " + s.traceId() : "") + ")")
                .collect(Collectors.joining("\n"));
    }

    public String policyContext(List<PolicyChunk> chunks) {
        if (chunks.isEmpty()) {
            return "(NO RELEVANT POLICY CONTEXT FOUND ABOVE THRESHOLD - do not describe any procedure; recommend "
                    + "MANUAL_REVIEW)";
        }
        return chunks.stream().map(c -> "<<<chunkId=" + c.chunkId() + " source=" + c.source() + " section="
                + c.section() + " \"" + c.sectionTitle() + "\" score=" + c.score() + "\n" + truncate(c.text(),
                MAX_CHUNK) + "\n>>>").collect(Collectors.joining("\n"));
    }

    public static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
