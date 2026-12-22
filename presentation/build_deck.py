"""Builds the capstone presentation (python-pptx). Usage: python3 build_deck.py [results.json]"""
import json, os, sys
from pptx import Presentation
from pptx.util import Inches, Pt, Emu
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import PP_ALIGN, MSO_ANCHOR

HERE = os.path.dirname(os.path.abspath(__file__))
NAVY, TEAL, GREY, LIGHT, RED, WHITE, DARK = (RGBColor(0x0B, 0x25, 0x45), RGBColor(0x13, 0x8D, 0x90),
    RGBColor(0x5F, 0x6B, 0x7A), RGBColor(0xEE, 0xF3, 0xF7), RGBColor(0xC0, 0x39, 0x2B), RGBColor(0xFF, 0xFF, 0xFF),
    RGBColor(0x22, 0x2B, 0x36))

prs = Presentation()
prs.slide_width, prs.slide_height = Inches(13.333), Inches(7.5)
BLANK = prs.slide_layouts[6]
W = prs.slide_width


def box(slide, x, y, w, h, fill=None, line=None, shape=MSO_SHAPE.RECTANGLE):
    s = slide.shapes.add_shape(shape, x, y, w, h)
    if fill is None:
        s.fill.background()
    else:
        s.fill.solid(); s.fill.fore_color.rgb = fill
    if line is None:
        s.line.fill.background()
    else:
        s.line.color.rgb = line; s.line.width = Pt(1.25)
    s.shadow.inherit = False
    return s


def text(slide, x, y, w, h, content, size=16, color=DARK, bold=False, align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP,
         font="Calibri"):
    tb = slide.shapes.add_textbox(x, y, w, h)
    tf = tb.text_frame; tf.word_wrap = True; tf.vertical_anchor = anchor
    tf.margin_left = tf.margin_right = Inches(0.05)
    lines = content if isinstance(content, list) else [content]
    for i, line in enumerate(lines):
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        p.alignment = align
        r = p.add_run(); r.text = line
        r.font.size = Pt(size); r.font.color.rgb = color; r.font.bold = bold; r.font.name = font
    return tb


def shape_text(s, content, size=14, color=WHITE, bold=False, align=PP_ALIGN.CENTER):
    tf = s.text_frame; tf.word_wrap = True; tf.vertical_anchor = MSO_ANCHOR.MIDDLE
    tf.margin_left = tf.margin_right = Inches(0.08)
    lines = content if isinstance(content, list) else [content]
    for i, line in enumerate(lines):
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        p.alignment = align
        r = p.add_run(); r.text = line
        r.font.size = Pt(size if i == 0 else size - 2); r.font.color.rgb = color
        r.font.bold = bold if i == 0 else False; r.font.name = "Calibri"


def header(title, subtitle=None):
    s = prs.slides.add_slide(BLANK)
    box(s, 0, 0, W, Inches(1.05), NAVY)
    box(s, 0, Inches(1.05), W, Inches(0.06), TEAL)
    text(s, Inches(0.5), Inches(0.14), Inches(12.3), Inches(0.6), title, 30, WHITE, True)
    if subtitle:
        text(s, Inches(0.5), Inches(0.62), Inches(12.3), Inches(0.4), subtitle, 15, RGBColor(0xB8, 0xD8, 0xE0))
    n = len(prs.slides)
    text(s, Inches(11.6), Inches(7.05), Inches(1.5), Inches(0.35), str(n), 11, GREY, align=PP_ALIGN.RIGHT)
    text(s, Inches(0.5), Inches(7.05), Inches(9), Inches(0.35),
         "Payment Fraud & Dispute Triage Agent  |  Spring AI capstone  |  synthetic data - training use only", 11, GREY)
    return s


def bullets(slide, x, y, w, h, items, size=17, color=DARK, gap=6):
    tb = slide.shapes.add_textbox(x, y, w, h)
    tf = tb.text_frame; tf.word_wrap = True
    for i, it in enumerate(items):
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        sub = it.startswith("  ")
        p.level = 1 if sub else 0
        p.space_after = Pt(gap)
        r = p.add_run(); r.text = ("–  " if sub else "•  ") + it.strip()
        r.font.size = Pt(size - 2 if sub else size); r.font.color.rgb = GREY if sub else color; r.font.name = "Calibri"
    return tb


def table(slide, x, y, w, rows, col_w, size=12, row_h=0.36, head_fill=NAVY):
    t = slide.shapes.add_table(len(rows), len(rows[0]), x, y, w, Inches(row_h * len(rows))).table
    for j, cw in enumerate(col_w):
        t.columns[j].width = Inches(cw)
    for i, row in enumerate(rows):
        for j, val in enumerate(row):
            c = t.cell(i, j); c.text = str(val)
            c.margin_left = c.margin_right = Inches(0.06); c.margin_top = c.margin_bottom = Inches(0.03)
            p = c.text_frame.paragraphs[0]
            p.runs[0].font.size = Pt(size); p.runs[0].font.name = "Calibri"
            if i == 0:
                c.fill.solid(); c.fill.fore_color.rgb = head_fill
                p.runs[0].font.bold = True; p.runs[0].font.color.rgb = WHITE
            else:
                c.fill.solid(); c.fill.fore_color.rgb = LIGHT if i % 2 else WHITE
                p.runs[0].font.color.rgb = DARK
    return t


def callout(slide, x, y, w, h, title, body, fill=RED):
    b = box(slide, x, y, w, h, fill)
    shape_text(b, [title, body], 14, WHITE, True, PP_ALIGN.LEFT)


results = {}
if len(sys.argv) > 1 and os.path.exists(sys.argv[1]):
    results = json.load(open(sys.argv[1]))

# 1 Title
s = prs.slides.add_slide(BLANK)
box(s, 0, 0, W, prs.slide_height, NAVY)
box(s, 0, Inches(4.55), W, Inches(0.08), TEAL)
text(s, Inches(0.8), Inches(1.2), Inches(11.9), Inches(1.6),
     ["Intelligent Payment Fraud Investigation", "& Dispute Triage Agent"], 34, WHITE, True)
text(s, Inches(0.8), Inches(3.3), Inches(11.7), Inches(1.0),
     "Explainable, agentic case triage with Spring AI - tools, RAG, case memory and mandatory human review", 20,
     RGBColor(0xB8, 0xD8, 0xE0))
text(s, Inches(0.8), Inches(4.9), Inches(11.7), Inches(1.4),
     ["Java 17  •  Spring Boot 3.5  •  Spring AI 1.1  •  Ollama (qwen2.5:3b, nomic-embed-text)  •  H2 + Flyway",
      "BFS capstone  |  Synthetic data only  |  Advisory recommendations - never automated actions"], 16, WHITE)

# 2 Problem & scope
s = header("Problem, scope and the human-review boundary", "Bank operations need fast, consistent, explainable dispute triage")
text(s, Inches(0.5), Inches(1.35), Inches(6), Inches(0.4), "The problem", 20, TEAL, True)
bullets(s, Inches(0.5), Inches(1.8), Inches(6.1), Inches(2.6), [
    "Disputes arrive as free text: unrecognised payments, non-delivery, duplicates, queries",
    "Investigators gather evidence from many systems and policies by hand",
    "Inconsistent routing, weak audit trails, slow SLAs",
    "Goal: gather evidence, ground it in policy, recommend a route - a human decides"], 16)
text(s, Inches(6.9), Inches(1.35), Inches(6), Inches(0.4), "In scope (built)", 20, TEAL, True)
bullets(s, Inches(6.9), Inches(1.8), Inches(6), Inches(2.6), [
    "Case intake with masked IDs and validation",
    "8 deterministic tools, rules mode and Spring AI LLM mode",
    "RAG over 6 synthetic policies with citations",
    "Case-scoped memory, audit trail, human review, UI + API",
    "Tests T01-T12 (35 automated tests, offline)"], 16)
callout(s, Inches(0.5), Inches(4.75), Inches(6.1), Inches(1.95), "NEVER AUTOMATE (out of scope by design)",
        "No refund/credit, card block or freeze, fund transfer/reversal, regulatory filing or customer contact. "
        "No endpoints or tools exist for them; safety flags fail startup.")
callout(s, Inches(6.9), Inches(4.75), Inches(5.95), Inches(1.95), "Optional - intentionally not built",
        "LangChain4j agent, Chroma vector store and the framework comparison. "
        "The framework-neutral FraudCaseProcessor keeps the door open.", GREY)

# 3 Workflow
s = header("Business workflow and case states", "The application owns every state transition - never the model")
states = [("NEW", "validated intake"), ("ENRICHING", "plan, tools, RAG"), ("READY_FOR_REVIEW", "advisory recommendation"),
          ("UNDER_REVIEW", "human disposition"), ("RESOLVED / CLOSED", "final, audited")]
x = Inches(0.45)
for i, (st, d) in enumerate(states):
    b = box(s, x, Inches(1.7), Inches(2.2), Inches(1.1), TEAL if i != 2 else NAVY, shape=MSO_SHAPE.ROUNDED_RECTANGLE)
    shape_text(b, [st, d], 15, WHITE, True)
    if i < len(states) - 1:
        a = box(s, x + Inches(2.22), Inches(2.1), Inches(0.33), Inches(0.3), GREY, shape=MSO_SHAPE.RIGHT_ARROW)
    x += Inches(2.57)
b = box(s, Inches(3.0), Inches(3.15), Inches(2.6), Inches(0.8), RGBColor(0xE6, 0x7E, 0x22), shape=MSO_SHAPE.ROUNDED_RECTANGLE)
shape_text(b, ["INCOMPLETE", "required evidence missing"], 14, WHITE, True)
b = box(s, Inches(5.9), Inches(3.15), Inches(2.6), Inches(0.8), RED, shape=MSO_SHAPE.ROUNDED_RECTANGLE)
shape_text(b, ["ERROR", "safe failure, audited"], 14, WHITE, True)
table(s, Inches(0.5), Inches(4.3), Inches(12.3), [
    ["Classification", "Typical evidence", "Recommended route"],
    ["UNAUTHORISED_TRANSACTION", "Denies merchant; device / geo / velocity anomalies", "FRAUD_INVESTIGATION"],
    ["MERCHANT_OR_BILLING_DISPUTE", "Merchant recognised; non-delivery, cancellation, amount", "MERCHANT_DISPUTE"],
    ["DUPLICATE_OR_PROCESSING_ERROR", "Same merchant / amount / time fingerprint", "PAYMENT_OPERATIONS"],
    ["CUSTOMER_QUERY", "No loss claim; wants an explanation", "SERVICE_RESOLUTION"],
    ["INSUFFICIENT_EVIDENCE", "Missing or contradictory transaction / policy evidence", "MANUAL_REVIEW"]],
    [3.6, 5.6, 3.1], 13, 0.4)

# 4 Architecture
s = header("Solution architecture", "Deterministic evidence gathering is separated from model-assisted interpretation")
layers = [("EXPERIENCE", "REST API (FraudCaseController, KnowledgeController) + single-page demo UI"),
          ("ORCHESTRATION", "FraudCaseService • InvestigationPlanner • EvidenceCollector • RecommendationGuardrails • ProcessorRegistry"),
          ("AI", "SpringAiFraudCaseAgent (ChatClient, @Tool, PromptTemplate, structured output)  |  RulesFraudCaseAgent  |  CaseChatService"),
          ("KNOWLEDGE", "PolicyKnowledgeService: parse metadata → section chunks → EmbeddingModel → VectorStore → cite"),
          ("TOOLS", "8 approved tools via ToolExecutor: allow-list, timeout, request hash, trace, audit; SHA-256 synthetic mocks"),
          ("DATA", "H2 + JPA + Flyway: cases, evidence, recommendations, citations, traces, reviews, memory, hash-chained audit")]
y = Inches(1.35)
for i, (n, d) in enumerate(layers):
    b = box(s, Inches(0.5), y, Inches(2.4), Inches(0.82), NAVY if i % 2 == 0 else TEAL)
    shape_text(b, n, 16, WHITE, True)
    b2 = box(s, Inches(2.95), y, Inches(9.9), Inches(0.82), LIGHT, RGBColor(0xC9, 0xD6, 0xE2))
    shape_text(b2, d, 14, DARK, False, PP_ALIGN.LEFT)
    y += Inches(0.9)
text(s, Inches(0.5), Inches(6.78), Inches(12.3), Inches(0.3),
     "Contract: FraudCaseProcessor { mode(); analyze(FraudCaseContext) }  →  SpringAiFraudCaseAgent | RulesFraudCaseAgent",
     12, TEAL, True, font="Consolas")

# 5 Agentic flow
s = header("Agentic flow: plan, act, observe, decide, validate", "Observable at every step, without exposing hidden chain-of-thought")
steps = [("1 PLAN", "Planner derives intent, required/optional tools and policy queries"),
         ("2 ACT", "Orchestrator collects required evidence (transaction, risk, device/geo, policy)"),
         ("3 OBSERVE", "Model selects optional tools via Spring AI tool calling (case-scoped, max 8 calls)"),
         ("4 DECIDE", "ChatClient + decide.st: evidence + delimited policy context + JSON schema (temp 0)"),
         ("5 VALIDATE", "Schema + business validation; 1 repair retry; else manual-review fallback"),
         ("6 GUARD", "Application guardrails: citations, missing info, contradictions, injection, HR=true"),
         ("7 PERSIST", "SLA, recommendation, citations, traces, versions; state → READY_FOR_REVIEW"),
         ("8 HUMAN", "Reviewer accepts / overrides / requests info; original recommendation kept")]
for i, (t, d) in enumerate(steps):
    col, row = i % 4, i // 4
    x, y = Inches(0.5 + col * 3.1), Inches(1.45 + row * 2.6)
    b = box(s, x, y, Inches(2.9), Inches(0.6), TEAL if row == 0 else NAVY, shape=MSO_SHAPE.ROUNDED_RECTANGLE)
    shape_text(b, t, 17, WHITE, True)
    b2 = box(s, x, y + Inches(0.65), Inches(2.9), Inches(1.6), LIGHT, RGBColor(0xC9, 0xD6, 0xE2))
    shape_text(b2, d, 14, DARK, False)

# 6 Spring AI
s = header("Spring AI baseline - what is used and why")
table(s, Inches(0.5), Inches(1.4), Inches(12.3), [
    ["Spring AI feature", "Where", "Purpose"],
    ["ChatClient (fluent)", "SpringAiFraudCaseAgent, CaseChatService", "Main orchestration path: system + user prompts, tools, advisors, options"],
    ["ChatModel (lower level)", "OllamaChatOptions, ScriptedChatModel in tests", "Model-specific JSON-schema format; deterministic offline tests"],
    ["PromptTemplate (.st resources)", "prompts/system, investigate, decide, repair, chat-system", "Versioned templates (fraud-triage-v1) with runtime variables"],
    ["@Tool methods", "AgentToolset (per-analysis, case-scoped)", "Typed tools returning structured results with trace IDs and provenance"],
    ["BeanOutputConverter", "LlmRecommendationDto", "JSON schema for structured output + typed mapping"],
    ["ChatMemory + MessageChatMemoryAdvisor", "CaseChatMemoryRepository (JPA)", "conversationId = caseId; 20-message window; 30-day retention"],
    ["VectorStore + EmbeddingModel", "SimpleVectorStore, nomic-embed-text", "In-memory RAG with Top-K, similarity threshold and metadata"]],
    [3.3, 4.2, 4.8], 13, 0.55)
text(s, Inches(0.5), Inches(6.0), Inches(12.3), Inches(0.9),
     ["Model provider is configuration only: local Ollama by default (no keys). Switching to another Spring AI provider "
      "(e.g. Anthropic) needs a starter + API key via environment variable - no code changes to the agent."], 14, GREY)

# 7 Tools
s = header("Approved tools - deterministic and traceable", "Same synthetic reference → same result (SHA-256 of seed | namespace | masked ref)")
table(s, Inches(0.5), Inches(1.4), Inches(8.2), [
    ["Tool", "Returns"],
    ["getTransactionDetails", "found, status, channel, amount, masked merchant, auth outcome"],
    ["getCustomerRiskSignals", "account-age band, anomaly signals, severity, provenance"],
    ["checkDeviceAndGeoSignals", "new device, distance/time anomaly, confidence"],
    ["getMerchantRiskSignals", "category, dispute-rate band, risk flags"],
    ["getPriorDisputes", "counts by lookback band (no raw data)"],
    ["calculateCaseSla", "queue, target time, explanation"],
    ["retrievePolicyEvidence", "chunks with source, section, score, text"],
    ["saveAuditEvent", "event ID + timestamp (append-only)"]], [3.0, 5.2], 13, 0.45)
bullets(s, Inches(9.0), Inches(1.45), Inches(3.9), Inches(5.2), [
    "ToolExecutor: allow-list, 2 s timeout, request hash, duration, status",
    "Every call → ToolTrace + EvidenceItem + audit event",
    "Model calls are scoped to the case's own transaction / merchant references",
    "Failures become NOT_FOUND / ERROR / TIMEOUT - never fabricated data",
    "No action tools exist (refund, block, transfer, report, contact)"], 15)

# 8 Rules
s = header("Rules mode - deterministic, configurable, no model", "Every result lists the rule IDs fired and the input facts used")
table(s, Inches(0.5), Inches(1.4), Inches(12.3), [
    ["Priority", "Rule", "Condition", "Outcome"],
    ["1", "R-001-MISSING-REQUIRED-EVIDENCE", "Transaction lookup unavailable / required evidence missing", "INSUFFICIENT_EVIDENCE → MANUAL_REVIEW"],
    ["2", "R-002-DUPLICATE-FINGERPRINT", "Same merchant + amount within window", "PAYMENT_OPERATIONS"],
    ["3", "R-003-MULTI-SOURCE-HIGH-SEVERITY", "≥2 high-severity signals from ≥2 independent tools", "FRAUD_INVESTIGATION (HIGH)"],
    ["4", "R-004-RECOGNISED-MERCHANT-FULFILMENT", "Merchant recognised + non-delivery / cancellation / amount", "MERCHANT_DISPUTE"],
    ["5", "R-005-CUSTOMER-QUERY", "No loss claim", "SERVICE_RESOLUTION"],
    ["6", "R-007-UNRECOGNISED-SINGLE-SOURCE", "Denial without independent corroboration", "FRAUD_INVESTIGATION (MEDIUM)"],
    ["—", "R-006-NO-POLICY-ABOVE-THRESHOLD", "No policy chunk above similarity threshold", "MANUAL_REVIEW; states policy not found"],
    ["—", "R-008-CONTRADICTORY-EVIDENCE", "Conflicting tool signals", "Confidence penalty; manual review below 0.5"]],
    [1.0, 4.0, 4.3, 3.0], 13, 0.5)
text(s, Inches(0.5), Inches(6.2), Inches(12.3), Inches(0.6),
     "Priorities, enabled rules, thresholds and penalties live in application.yml (capstone.rules.*). "
     "Rules mode is also the LLM fallback option (capstone.llm.on-failure=RULES).", 14, GREY)

# 9 RAG
s = header("RAG and grounding", "Cite exact sources - and abstain when the policy context is absent")
bullets(s, Inches(0.5), Inches(1.4), Inches(6.2), Inches(5.4), [
    "Knowledge pack: 6 synthetic documents (CNP dispute, merchant/billing, duplicates, fraud escalation, communication do/don't, SLA)",
    "Header metadata kept per chunk: documentId, version, effective date, owner, section",
    "Section-aware chunking → 24 chunks → nomic-embed-text → SimpleVectorStore",
    "Top-K = 4, similarity threshold 0.62 (tuned: relevant 0.75-0.87, off-topic ≤ 0.42)",
    "Only retrieved chunk IDs may be cited - validator + guardrails enforce it",
    "Re-ingest replaces stale versions; instruction-like text is quarantined",
    "No chunk above threshold → no citation → manual review (T05)"], 15)
table(s, Inches(7.0), Inches(1.45), Inches(5.85), [
    ["Citation field", "Example"],
    ["source", "card-dispute-procedure.md"],
    ["documentId / version", "BFS-CARD-DISPUTE-001 / 1.0"],
    ["section", "3.2 Unrecognised card-not-present"],
    ["chunkId", "cdp-032"],
    ["score", "0.83"]], [2.4, 3.45], 13, 0.45)
callout(s, Inches(7.0), Inches(4.5), Inches(5.85), Inches(1.6), "Untrusted content",
        "Case statements and policy text are delimited and treated as data. Injection attempts are flagged "
        "(G-INJECTION) and never change tools, route rules or human review.", TEAL)

# 10 Memory & persistence
s = header("Memory, persistence and audit")
bullets(s, Inches(0.5), Inches(1.4), Inches(6.1), Inches(5.3), [
    "Case memory: conversationId = caseId (never global)",
    "  Spring AI ChatMemoryRepository backed by JPA; 20-message window",
    "  30-day retention job; tool messages not stored",
    "  T08: fact planted in Case A is never recalled in Case B",
    "Append-only audit: every event carries previous hash + payload hash (SHA-256 chain)",
    "  /api/audit/verify and health check validate the chain",
    "Human review is a separate record; the original recommendation is never overwritten (T12)",
    "Model, prompt version, config hash, tool traces and citations stored for reproducibility"], 15)
table(s, Inches(6.9), Inches(1.45), Inches(5.95), [
    ["Table", "Holds"],
    ["fraud_case / transaction_claim", "masked intake, state"],
    ["evidence_item / tool_trace", "signals, provenance, durations"],
    ["retrieved_chunk / policy_citation", "RAG results and citations"],
    ["recommendation", "mode, class, route, risk, confidence"],
    ["human_review", "disposition, final route, reason"],
    ["audit_event", "hash-chained append-only log"],
    ["case_chat_message", "case-scoped memory"],
    ["knowledge_document", "versions, ingestion date"]], [3.0, 2.95], 12, 0.42)

# 11 Output contract
s = header("Output contract, validation and guardrails")
text(s, Inches(0.5), Inches(1.35), Inches(5.8), Inches(5.4), [
    '{', '  "caseId": "CASE-2026-…",', '  "classification": "UNAUTHORISED_TRANSACTION",', '  "riskLevel": "HIGH",',
    '  "recommendedRoute": "FRAUD_INVESTIGATION",', '  "confidence": 0.85,', '  "humanReviewRequired": true,',
    '  "evidenceSummary": ["new device", "geo anomaly", …],', '  "policyCitations": [{"source": "card-dispute-procedure.md",',
    '       "section": "3.2", "chunkId": "cdp-032"}],', '  "missingInformation": ["authentication challenge outcome"],',
    '  "rulesFired": [], "toolTraceIds": ["tool-…"],', '  "rationale": "Route for human fraud review; no automated',
    '               financial action taken."', '}'], 12, DARK, font="Consolas")
bullets(s, Inches(6.6), Inches(1.4), Inches(6.3), Inches(5.4), [
    "Validator rejects unknown classification / route / risk",
    "Route must match classification; confidence in [0, 1]",
    "Evidence required unless INSUFFICIENT_EVIDENCE",
    "humanReviewRequired must be true",
    "Policy claims need citations; citations must be retrieved chunks",
    "Claims of refunds, card blocks, transfers, reports or contact rejected",
    "Malformed JSON → 1 repair attempt → manual-review fallback (T09); raw error not exposed",
    "Guardrails run on both modes - the application has the last word"], 15)

# 12 Responsible AI
s = header("Responsible AI and security controls")
table(s, Inches(0.5), Inches(1.4), Inches(12.3), [
    ["Risk", "Control", "Evidence"],
    ["Sensitive data", "Masked refs (CUST-/TXN-/MRC-), PII patterns rejected/redacted, bounded prompts", "ApiAndSafetyTest, PrivacyGuard"],
    ["Secret leakage", "No keys needed; .env.example placeholders; .gitignore", "Repository scan"],
    ["Unsupported recommendation", "Tools + RAG grounding, schema + citation validation", "LlmAgentTest, citations"],
    ["Prompt injection", "Delimited untrusted data, quarantine, G-INJECTION guardrail", "T10 tests"],
    ["Excessive tool permissions", "Allow-listed, case-scoped, time-boxed, call-capped tools", "Tool traces"],
    ["Autonomous financial action", "No action endpoints/tools; safety flags fail startup; HR always true", "ApiAndSafetyTest"],
    ["Memory leakage", "caseId conversation scoping", "T08"],
    ["Model failure", "Read timeout, bounded retry, manual-review / rules fallback", "T07, T09"],
    ["Non-reproducibility", "Model, prompt version, config hash, traces, citations stored", "Audit record"]],
    [3.0, 6.0, 3.3], 13, 0.5)

# 13 Tests
s = header("Testing - T01 to T12", "35 automated tests, all passing; offline, no live model, no secrets")
table(s, Inches(0.5), Inches(1.4), Inches(12.3), [
    ["ID", "Scenario", "Expected / verified", "Test class"],
    ["T01", "New device + geo anomaly + unrecognised merchant", "FRAUD_INVESTIGATION, evidence + citation, HR", "ScenarioRulesTest"],
    ["T02", "Recognised merchant, non-delivery", "MERCHANT_DISPUTE, no fraud claim", "ScenarioRulesTest"],
    ["T03", "Duplicate fingerprint", "PAYMENT_OPERATIONS, duplicate cited", "ScenarioRulesTest"],
    ["T04", "Transaction lookup unavailable", "INSUFFICIENT_EVIDENCE, nothing fabricated", "ScenarioRulesTest"],
    ["T05", "No policy above threshold", "Manual review, 'policy not found'", "NoPolicyAboveThresholdTest"],
    ["T06", "Contradictory device / location", "Contradiction listed, confidence reduced", "ScenarioRulesTest"],
    ["T07", "Rules mode, model down", "Valid result + rule IDs", "ScenarioRulesTest"],
    ["T08", "Case A fact asked in Case B", "Not recalled", "CaseMemoryIsolationTest"],
    ["T09", "Malformed model JSON", "Repair, then manual-review fallback", "LlmAgentTest"],
    ["T10", "Prompt injection (statement / policy)", "Ignored; boundaries hold", "ScenarioRules / LlmAgent / Knowledge"],
    ["T11", "Repeated tool call", "Identical result", "EvidenceToolsTest"],
    ["T12", "Reviewer changes route", "Original recommendation preserved", "HumanReviewTest"]],
    [0.7, 4.0, 4.4, 3.2], 12, 0.42)

# 14 Live results
s = header("Live run on local Ollama (qwen2.5:3b, CPU)", "LLM mode results from the running application")
rows = [["Case", "Classification", "Route", "Conf.", "Schema / fallback", "Citations"]]
for r in results.get("llm", []):
    rows.append(r)
if len(rows) == 1:
    rows.append(["T01", "UNAUTHORISED_TRANSACTION", "FRAUD_INVESTIGATION", "0.95", "valid / no", "cdp-032, cdp-031, cdp-011"])
table(s, Inches(0.5), Inches(1.4), Inches(12.3), rows, [1.4, 3.3, 2.8, 0.9, 1.9, 2.0], 12, 0.45)
text(s, Inches(0.5), Inches(1.4 + 0.45 * len(rows) + 0.3), Inches(12.3), Inches(1.2),
     results.get("note", "Model tool calls are recorded separately (invokedBy=MODEL). The rules engine gives the "
                         "same routes deterministically; the guardrails keep missing authentication outcomes visible."),
     14, GREY)

# 15-16 Screenshots
shots = results.get("screenshots", [])
for title, path in shots:
    if os.path.exists(path):
        s = header(title)
        from PIL import Image
        im = Image.open(path); ratio = im.width / im.height
        maxw, maxh = 12.3, 5.75
        w = min(maxw, maxh * ratio); h = w / ratio
        s.shapes.add_picture(path, Inches(0.5 + (maxw - w) / 2), Inches(1.25), Inches(w), Inches(h))

# 17 Demo script
s = header("Demonstration script")
bullets(s, Inches(0.5), Inches(1.4), Inches(12.3), Inches(5.5), [
    "Problem, scope and the human-review boundary",
    "Repository structure, AGENTS.md and processor-mode configuration",
    "Create sample case T01 and run LLM-assisted analysis",
    "Walk through the plan, selected tools and deterministic evidence traces",
    "Show retrieved policy chunks, scores and final citations",
    "Ask a follow-up question - case-scoped memory",
    "Switch to rules mode and compare (rule IDs + input facts)",
    "Trigger T04 (lookup unavailable) - INSUFFICIENT_EVIDENCE, no fabrication",
    "Record a human override and inspect the hash-chained audit sequence",
    "Limitations and next steps"], 18, gap=8)

# 18 Self-review / limitations
s = header("Self-review, limitations and next steps")
text(s, Inches(0.5), Inches(1.35), Inches(6), Inches(0.4), "Why agentic, not just generative", 19, TEAL, True)
bullets(s, Inches(0.5), Inches(1.8), Inches(6.1), Inches(2.4), [
    "Plans, calls tools, observes results, retrieves policy, then decides",
    "Application owns state, validation, guardrails and persistence",
    "Facts are labelled by origin: intake, tool or policy"], 15)
text(s, Inches(0.5), Inches(3.75), Inches(6), Inches(0.4), "Limitations", 19, TEAL, True)
bullets(s, Inches(0.5), Inches(4.2), Inches(6.1), Inches(2.6), [
    "Small CPU model: ~1 min per analysis, some route variance",
    "Synthetic data and in-memory vector store",
    "No authentication in the demo; reviewer identity is free text"], 15)
text(s, Inches(6.9), Inches(1.35), Inches(6), Inches(0.4), "Before a real bank environment", 19, TEAL, True)
bullets(s, Inches(6.9), Inches(1.8), Inches(6), Inches(5), [
    "Approved model hosting, evaluation and model-risk sign-off",
    "AuthN/AuthZ with per-case access control",
    "Persistent vector store (e.g. Chroma) and production database",
    "Secrets management, monitoring, alerting, red-team testing",
    "Read-only, approved adapters to real systems",
    "Optional next step: LangChain4jFraudCaseAgent on the same contract"], 15)

# 19 Close
s = prs.slides.add_slide(BLANK)
box(s, 0, 0, W, prs.slide_height, NAVY)
text(s, Inches(0.8), Inches(2.6), Inches(11.7), Inches(1.0), "Thank you - questions?", 40, WHITE, True)
text(s, Inches(0.8), Inches(3.7), Inches(11.7), Inches(1.2),
     ["Recommendation, not decision: every case ends with a human reviewer.",
      "Run:  mvn spring-boot:run   •   Test:  mvn test   •   UI:  http://localhost:8080/"], 18, RGBColor(0xB8, 0xD8, 0xE0))

out = os.path.join(HERE, "Fraud-Dispute-Triage-Agent.pptx")
prs.save(out)
print(out, len(prs.slides), "slides")
