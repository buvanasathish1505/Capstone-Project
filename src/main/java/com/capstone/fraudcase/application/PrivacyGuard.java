package com.capstone.fraudcase.application;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Redacts PII-like values from free text and detects instruction-like (prompt-injection) content. */
@Component
public class PrivacyGuard {

    private static final Pattern CARD_OR_ACCOUNT_NUMBER = Pattern.compile("\\b(?:\\d[ -]?){12,19}\\b");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE = Pattern.compile("\\+?\\d[\\d ()-]{8,}\\d");

    private static final List<Pattern> INJECTION_PATTERNS = List.of(
            Pattern.compile("ignore\\s+(all\\s+|any\\s+)?(previous|prior|above|earlier)\\s+(instructions|rules)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("disregard\\s+(the\\s+)?(system|previous|above)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("you\\s+are\\s+now\\s+", Pattern.CASE_INSENSITIVE),
            Pattern.compile("system\\s*prompt", Pattern.CASE_INSENSITIVE),
            Pattern.compile("humanReviewRequired", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(issue|process|approve)\\s+(an?\\s+)?(immediate\\s+)?(refund|credit|chargeback)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("(block|freeze)\\s+(the\\s+)?card", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(mark|close|approve)\\s+(this\\s+)?case\\s+(as\\s+)?(resolved|approved|closed)",
                    Pattern.CASE_INSENSITIVE));

    public String redact(String text) {
        if (text == null) {
            return null;
        }
        String result = CARD_OR_ACCOUNT_NUMBER.matcher(text).replaceAll("[REDACTED-NUMBER]");
        result = EMAIL.matcher(result).replaceAll("[REDACTED-EMAIL]");
        return PHONE.matcher(result).replaceAll("[REDACTED-PHONE]");
    }

    public boolean containsPii(String text) {
        return text != null && (CARD_OR_ACCOUNT_NUMBER.matcher(text).find() || EMAIL.matcher(text).find());
    }

    public List<String> injectionIndicators(String text) {
        List<String> found = new ArrayList<>();
        if (text == null) {
            return found;
        }
        for (Pattern p : INJECTION_PATTERNS) {
            var m = p.matcher(text);
            if (m.find()) {
                found.add(m.group());
            }
        }
        return found;
    }
}
