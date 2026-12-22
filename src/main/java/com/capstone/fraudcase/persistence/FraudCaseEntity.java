package com.capstone.fraudcase.persistence;

import com.capstone.fraudcase.domain.CaseState;
import com.capstone.fraudcase.domain.Enums.AccountAgeBand;
import com.capstone.fraudcase.domain.Enums.ClaimedIssue;
import com.capstone.fraudcase.domain.Enums.ContactOutcome;
import com.capstone.fraudcase.domain.Enums.IntakeChannel;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "fraud_case")
public class FraudCaseEntity {

    @Id
    @Column(name = "case_id")
    private String caseId;
    @Enumerated(EnumType.STRING)
    private CaseState state;
    @Enumerated(EnumType.STRING)
    private IntakeChannel channel;
    private Instant reportedAt;
    private String statement;
    private String customerRef;
    @Enumerated(EnumType.STRING)
    private AccountAgeBand accountAgeBand;
    private Boolean customerPresent;
    private Boolean recognisesMerchant;
    private Boolean cardPossession;
    @Enumerated(EnumType.STRING)
    private ClaimedIssue claimedIssue;
    @Enumerated(EnumType.STRING)
    private ContactOutcome contactOutcome;
    private String claimNote;
    private boolean consentToInvestigate;
    private String attachmentsMetadata;
    @Enumerated(EnumType.STRING)
    private ProcessorMode lastProcessorMode;
    private Instant createdAt;
    private Instant updatedAt;
    @Version
    private long version;

    public String getCaseId() { return caseId; }
    public void setCaseId(String caseId) { this.caseId = caseId; }
    public CaseState getState() { return state; }
    public void setState(CaseState state) { this.state = state; }
    public IntakeChannel getChannel() { return channel; }
    public void setChannel(IntakeChannel channel) { this.channel = channel; }
    public Instant getReportedAt() { return reportedAt; }
    public void setReportedAt(Instant reportedAt) { this.reportedAt = reportedAt; }
    public String getStatement() { return statement; }
    public void setStatement(String statement) { this.statement = statement; }
    public String getCustomerRef() { return customerRef; }
    public void setCustomerRef(String customerRef) { this.customerRef = customerRef; }
    public AccountAgeBand getAccountAgeBand() { return accountAgeBand; }
    public void setAccountAgeBand(AccountAgeBand accountAgeBand) { this.accountAgeBand = accountAgeBand; }
    public Boolean getCustomerPresent() { return customerPresent; }
    public void setCustomerPresent(Boolean customerPresent) { this.customerPresent = customerPresent; }
    public Boolean getRecognisesMerchant() { return recognisesMerchant; }
    public void setRecognisesMerchant(Boolean recognisesMerchant) { this.recognisesMerchant = recognisesMerchant; }
    public Boolean getCardPossession() { return cardPossession; }
    public void setCardPossession(Boolean cardPossession) { this.cardPossession = cardPossession; }
    public ClaimedIssue getClaimedIssue() { return claimedIssue; }
    public void setClaimedIssue(ClaimedIssue claimedIssue) { this.claimedIssue = claimedIssue; }
    public ContactOutcome getContactOutcome() { return contactOutcome; }
    public void setContactOutcome(ContactOutcome contactOutcome) { this.contactOutcome = contactOutcome; }
    public String getClaimNote() { return claimNote; }
    public void setClaimNote(String claimNote) { this.claimNote = claimNote; }
    public boolean isConsentToInvestigate() { return consentToInvestigate; }
    public void setConsentToInvestigate(boolean consentToInvestigate) { this.consentToInvestigate = consentToInvestigate; }
    public String getAttachmentsMetadata() { return attachmentsMetadata; }
    public void setAttachmentsMetadata(String attachmentsMetadata) { this.attachmentsMetadata = attachmentsMetadata; }
    public ProcessorMode getLastProcessorMode() { return lastProcessorMode; }
    public void setLastProcessorMode(ProcessorMode lastProcessorMode) { this.lastProcessorMode = lastProcessorMode; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public long getVersion() { return version; }
}
