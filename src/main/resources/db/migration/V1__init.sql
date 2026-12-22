CREATE TABLE fraud_case (
    case_id                 VARCHAR(40)  PRIMARY KEY,
    state                   VARCHAR(30)  NOT NULL,
    channel                 VARCHAR(30)  NOT NULL,
    reported_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    statement               VARCHAR(2000) NOT NULL,
    customer_ref            VARCHAR(40)  NOT NULL,
    account_age_band        VARCHAR(30)  NOT NULL,
    customer_present        BOOLEAN,
    recognises_merchant     BOOLEAN,
    card_possession         BOOLEAN,
    claimed_issue           VARCHAR(40)  NOT NULL,
    contact_outcome         VARCHAR(40),
    claim_note              VARCHAR(1000),
    consent_to_investigate  BOOLEAN      NOT NULL,
    attachments_metadata    VARCHAR(4000),
    last_processor_mode     VARCHAR(10),
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    version                 BIGINT       NOT NULL
);

CREATE TABLE transaction_claim (
    claim_id         VARCHAR(40)  PRIMARY KEY,
    case_id          VARCHAR(40)  NOT NULL REFERENCES fraud_case (case_id),
    transaction_ref  VARCHAR(40)  NOT NULL,
    txn_timestamp    TIMESTAMP WITH TIME ZONE,
    amount           DECIMAL(15, 2) NOT NULL,
    currency         VARCHAR(3)   NOT NULL,
    merchant         VARCHAR(60)  NOT NULL,
    channel          VARCHAR(20)  NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    issue_type       VARCHAR(40)  NOT NULL,
    CONSTRAINT uq_txn_per_case UNIQUE (case_id, transaction_ref)
);

CREATE TABLE evidence_item (
    evidence_id  VARCHAR(40)  PRIMARY KEY,
    case_id      VARCHAR(40)  NOT NULL REFERENCES fraud_case (case_id),
    run_id       VARCHAR(40)  NOT NULL,
    type         VARCHAR(60)  NOT NULL,
    signal_value VARCHAR(500) NOT NULL,
    severity     VARCHAR(10)  NOT NULL,
    source       VARCHAR(60)  NOT NULL,
    trace_id     VARCHAR(40),
    observed_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_evidence_case ON evidence_item (case_id, run_id);

CREATE TABLE recommendation (
    recommendation_id     VARCHAR(40)  PRIMARY KEY,
    case_id               VARCHAR(40)  NOT NULL REFERENCES fraud_case (case_id),
    run_id                VARCHAR(40)  NOT NULL,
    mode                  VARCHAR(10)  NOT NULL,
    classification        VARCHAR(40)  NOT NULL,
    route                 VARCHAR(30)  NOT NULL,
    risk                  VARCHAR(10)  NOT NULL,
    confidence            DOUBLE PRECISION NOT NULL,
    human_review_required BOOLEAN      NOT NULL,
    rationale             VARCHAR(2000) NOT NULL,
    evidence_summary      VARCHAR(4000) NOT NULL,
    missing_information   VARCHAR(4000) NOT NULL,
    contradictions        VARCHAR(4000) NOT NULL,
    rules_fired           VARCHAR(1000) NOT NULL,
    rule_input_facts      VARCHAR(4000) NOT NULL,
    idempotency_key       VARCHAR(80),
    tool_trace_ids        VARCHAR(2000) NOT NULL,
    guardrails_applied    VARCHAR(2000) NOT NULL,
    plan_steps            VARCHAR(4000) NOT NULL,
    schema_valid          BOOLEAN      NOT NULL,
    validation_errors     VARCHAR(4000) NOT NULL,
    fallback_used         BOOLEAN      NOT NULL,
    model_name            VARCHAR(100),
    prompt_version        VARCHAR(40),
    config_version        VARCHAR(80)  NOT NULL,
    sla_queue             VARCHAR(40),
    sla_target_at         TIMESTAMP WITH TIME ZONE,
    sla_explanation       VARCHAR(500),
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_recommendation_case ON recommendation (case_id, created_at);
CREATE UNIQUE INDEX ux_recommendation_idem ON recommendation (case_id, idempotency_key);

CREATE TABLE policy_citation (
    citation_id        VARCHAR(40)  PRIMARY KEY,
    recommendation_id  VARCHAR(40)  NOT NULL REFERENCES recommendation (recommendation_id),
    source             VARCHAR(120) NOT NULL,
    section            VARCHAR(20)  NOT NULL,
    chunk_id           VARCHAR(80)  NOT NULL,
    document_id        VARCHAR(60),
    doc_version        VARCHAR(20),
    score              DOUBLE PRECISION
);

CREATE TABLE retrieved_chunk (
    id            VARCHAR(40)  PRIMARY KEY,
    case_id       VARCHAR(40)  NOT NULL REFERENCES fraud_case (case_id),
    run_id        VARCHAR(40)  NOT NULL,
    query_text    VARCHAR(500) NOT NULL,
    chunk_id      VARCHAR(80)  NOT NULL,
    document_id   VARCHAR(60)  NOT NULL,
    doc_version   VARCHAR(20)  NOT NULL,
    source        VARCHAR(120) NOT NULL,
    section       VARCHAR(20)  NOT NULL,
    section_title VARCHAR(200),
    score         DOUBLE PRECISION NOT NULL,
    excerpt       VARCHAR(1200) NOT NULL,
    retrieved_by  VARCHAR(20)  NOT NULL,
    retrieved_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE tool_trace (
    trace_id        VARCHAR(40)  PRIMARY KEY,
    case_id         VARCHAR(40)  NOT NULL REFERENCES fraud_case (case_id),
    run_id          VARCHAR(40)  NOT NULL,
    tool_name       VARCHAR(60)  NOT NULL,
    invoked_by      VARCHAR(20)  NOT NULL,
    request_summary VARCHAR(300) NOT NULL,
    request_hash    VARCHAR(64)  NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    duration_ms     BIGINT       NOT NULL,
    result_summary  VARCHAR(2000) NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_tool_trace_case ON tool_trace (case_id, run_id);

CREATE TABLE audit_event (
    event_id     VARCHAR(40)  PRIMARY KEY,
    sequence_no  BIGINT       NOT NULL UNIQUE,
    case_id      VARCHAR(40),
    event_type   VARCHAR(50)  NOT NULL,
    actor_type   VARCHAR(20)  NOT NULL,
    actor_id     VARCHAR(80)  NOT NULL,
    summary      VARCHAR(1000) NOT NULL,
    payload_hash VARCHAR(64)  NOT NULL,
    prev_hash    VARCHAR(64)  NOT NULL,
    chain_hash   VARCHAR(64)  NOT NULL,
    occurred_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_audit_case ON audit_event (case_id, sequence_no);

CREATE TABLE human_review (
    review_id          VARCHAR(40)  PRIMARY KEY,
    case_id            VARCHAR(40)  NOT NULL REFERENCES fraud_case (case_id),
    recommendation_id  VARCHAR(40),
    reviewer           VARCHAR(80)  NOT NULL,
    disposition        VARCHAR(40)  NOT NULL,
    recommended_route  VARCHAR(30),
    final_route        VARCHAR(30),
    reason             VARCHAR(1000) NOT NULL,
    notes              VARCHAR(2000),
    reviewed_at        TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE case_chat_message (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id VARCHAR(40)  NOT NULL,
    message_index   INT          NOT NULL,
    message_type    VARCHAR(20)  NOT NULL,
    content         CLOB         NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_chat_conversation ON case_chat_message (conversation_id, message_index);

CREATE TABLE knowledge_document (
    document_id    VARCHAR(60)  PRIMARY KEY,
    version        VARCHAR(20)  NOT NULL,
    status         VARCHAR(30)  NOT NULL,
    owner          VARCHAR(120) NOT NULL,
    effective_date VARCHAR(20)  NOT NULL,
    source         VARCHAR(120) NOT NULL,
    content_hash   VARCHAR(64)  NOT NULL,
    chunk_count    INT          NOT NULL,
    ingested_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
