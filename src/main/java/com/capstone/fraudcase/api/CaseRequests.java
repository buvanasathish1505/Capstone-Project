package com.capstone.fraudcase.api;

import com.capstone.fraudcase.domain.Enums.AccountAgeBand;
import com.capstone.fraudcase.domain.Enums.ClaimedIssue;
import com.capstone.fraudcase.domain.Enums.ContactOutcome;
import com.capstone.fraudcase.domain.Enums.Disposition;
import com.capstone.fraudcase.domain.Enums.IntakeChannel;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.domain.Enums.TransactionChannel;
import com.capstone.fraudcase.domain.Enums.TransactionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Validated API request contracts. Identifiers must be masked/tokenised synthetic references. */
public final class CaseRequests {
    private CaseRequests() {
    }

    public static final String CUSTOMER_REF = "^CUST-[A-Z0-9]{2,12}$";
    public static final String TRANSACTION_REF = "^TXN-[A-Z0-9-]{1,20}$";
    public static final String MERCHANT_REF = "^MRC-[A-Z0-9-]{2,24}$";

    public record CreateCaseRequest(
            @NotNull IntakeChannel channel,
            @PastOrPresent Instant reportedAt,
            @NotNull @Pattern(regexp = CUSTOMER_REF, message = "must be a masked reference such as CUST-9F2A")
            String customerRef,
            @NotNull AccountAgeBand accountAgeBand,
            Boolean customerPresent,
            @NotBlank @Size(max = 2000) String statement,
            @NotEmpty @Size(max = 10) List<@Valid @NotNull TransactionRequest> transactions,
            @NotNull @Valid ClaimRequest claim,
            @Size(max = 5) List<@Valid @NotNull AttachmentMetadata> attachmentsMetadata) {
    }

    public record TransactionRequest(
            @NotNull @Pattern(regexp = TRANSACTION_REF, message = "must be a masked reference such as TXN-801")
            String transactionId,
            @PastOrPresent Instant timestamp,
            @NotNull @Positive @DecimalMax("1000000.00") @Digits(integer = 13, fraction = 2) BigDecimal amount,
            @NotNull @Pattern(regexp = "^(USD|EUR|GBP|INR)$", message = "must be one of USD, EUR, GBP, INR")
            String currency,
            @NotNull @Pattern(regexp = MERCHANT_REF, message = "must be a masked reference such as MRC-STREAM-14")
            String merchant,
            @NotNull TransactionChannel channel,
            @NotNull TransactionStatus status) {
    }

    public record ClaimRequest(
            @NotNull Boolean recognisesMerchant,
            Boolean cardPossession,
            @NotNull ClaimedIssue claimedIssue,
            ContactOutcome contactOutcome,
            @Size(max = 500) String note,
            @NotNull Boolean consentToInvestigate) {
    }

    public record AttachmentMetadata(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{1,80}$") String fileName,
            @NotBlank @Pattern(regexp = "^(application/pdf|image/png|image/jpeg|text/plain)$") String contentType,
            @Min(1) @Max(10_000_000) long sizeBytes) {
    }

    public record AnalyzeRequest(ProcessorMode mode) {
    }

    public record ChatRequest(@NotBlank @Size(max = 1000) String question, ProcessorMode mode) {
    }

    public record ReviewRequest(
            @NotNull @Pattern(regexp = "^[A-Za-z0-9._-]{2,40}$") String reviewer,
            @NotNull Disposition disposition,
            Route finalRoute,
            @NotBlank @Size(max = 500) String reason,
            @Size(max = 2000) String notes) {
    }

    public record IngestDocumentRequest(
            @NotBlank @Pattern(regexp = "^[a-z0-9][a-z0-9-]{1,60}\\.md$") String source,
            @NotBlank @Size(max = 50_000) String content) {
    }
}
