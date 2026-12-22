package com.capstone.fraudcase.domain;

/** Controlled vocabularies used by intake, tools, rules and the output contract. */
public final class Enums {
    private Enums() {
    }

    public enum IntakeChannel { CALL_CENTRE, BRANCH, ONLINE_BANKING, MOBILE_APP, EMAIL }

    public enum AccountAgeBand { UNDER_6_MONTHS, SIX_TO_24_MONTHS, OVER_2_YEARS }

    public enum TransactionChannel { ECOMMERCE, POS, ATM, MOTO, CONTACTLESS, RECURRING }

    public enum TransactionStatus { POSTED, PENDING, DECLINED, REVERSED }

    public enum ClaimedIssue { UNAUTHORISED, NOT_RECEIVED, CANCELLED_STILL_CHARGED, INCORRECT_AMOUNT, DUPLICATE_CHARGE, QUERY }

    public enum ContactOutcome { CUSTOMER_ON_CALL, CALLBACK_COMPLETED, NOT_REACHED, NOT_ATTEMPTED }

    public enum Classification {
        UNAUTHORISED_TRANSACTION, MERCHANT_OR_BILLING_DISPUTE, DUPLICATE_OR_PROCESSING_ERROR, CUSTOMER_QUERY, INSUFFICIENT_EVIDENCE
    }

    public enum RiskLevel { LOW, MEDIUM, HIGH }

    public enum Route { FRAUD_INVESTIGATION, MERCHANT_DISPUTE, PAYMENT_OPERATIONS, SERVICE_RESOLUTION, MANUAL_REVIEW }

    public enum ProcessorMode { LLM, RULES }

    public enum Severity { LOW, MEDIUM, HIGH }

    public enum Disposition { ACCEPT_RECOMMENDATION, OVERRIDE_ROUTE, REQUEST_MORE_INFORMATION, CLOSE_INSUFFICIENT_EVIDENCE }

    public enum ActorType { SYSTEM, HUMAN, AGENT, MODEL, TOOL }

    public enum InvokedBy { ORCHESTRATOR, MODEL }

    /** Actions that are deliberately out of scope and can never be executed by this application. */
    public enum BlockedAction { ISSUE_CREDIT, BLOCK_CARD, TRANSFER_FUNDS, FILE_REGULATORY_REPORT, CONTACT_CUSTOMER }

    public static Route expectedRoute(Classification classification) {
        return switch (classification) {
            case UNAUTHORISED_TRANSACTION -> Route.FRAUD_INVESTIGATION;
            case MERCHANT_OR_BILLING_DISPUTE -> Route.MERCHANT_DISPUTE;
            case DUPLICATE_OR_PROCESSING_ERROR -> Route.PAYMENT_OPERATIONS;
            case CUSTOMER_QUERY -> Route.SERVICE_RESOLUTION;
            case INSUFFICIENT_EVIDENCE -> Route.MANUAL_REVIEW;
        };
    }
}
