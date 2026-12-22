package com.capstone.fraudcase.api;

import com.capstone.fraudcase.api.CaseRequests.AnalyzeRequest;
import com.capstone.fraudcase.api.CaseRequests.ChatRequest;
import com.capstone.fraudcase.api.CaseRequests.CreateCaseRequest;
import com.capstone.fraudcase.api.CaseRequests.ReviewRequest;
import com.capstone.fraudcase.application.AuditService;
import com.capstone.fraudcase.application.CaseChatService;
import com.capstone.fraudcase.application.CaseChatService.ChatAnswer;
import com.capstone.fraudcase.application.CaseQueryService;
import com.capstone.fraudcase.application.CaseQueryService.CaseSummary;
import com.capstone.fraudcase.application.CaseQueryService.CaseView;
import com.capstone.fraudcase.application.FraudCaseService;
import com.capstone.fraudcase.application.FraudCaseService.ReviewOutcome;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Thin controller: validation at the boundary, orchestration in services. There are intentionally no endpoints for
 * credit, refunds, card blocks, fund movements, regulatory filing or customer contact.
 */
@RestController
@RequestMapping("/api")
public class FraudCaseController {

    private final FraudCaseService service;
    private final CaseQueryService query;
    private final CaseChatService chat;
    private final AuditService audit;

    public FraudCaseController(FraudCaseService service, CaseQueryService query, CaseChatService chat,
                               AuditService audit) {
        this.service = service;
        this.query = query;
        this.chat = chat;
        this.audit = audit;
    }

    @PostMapping("/cases")
    public ResponseEntity<CaseView> create(@Valid @RequestBody CreateCaseRequest request) {
        String caseId = service.createCase(request);
        return ResponseEntity.created(URI.create("/api/cases/" + caseId)).body(query.view(caseId));
    }

    @GetMapping("/cases")
    public List<CaseSummary> list() {
        return query.recent();
    }

    @PostMapping("/cases/{caseId}/analyze")
    public ResponseEntity<CaseView> analyze(@PathVariable String caseId,
                                            @RequestBody(required = false) AnalyzeRequest request,
                                            @RequestHeader(value = "Idempotency-Key", required = false)
                                            String idempotencyKey) {
        var outcome = service.analyze(caseId, request == null ? null : request.mode(), idempotencyKey);
        return ResponseEntity.status(outcome.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .header("X-Recommendation-Id", outcome.recommendationId())
                .header("X-Idempotent-Replay", String.valueOf(outcome.replayed()))
                .body(query.view(caseId));
    }

    @GetMapping("/cases/{caseId}")
    public CaseView get(@PathVariable String caseId) {
        return query.view(caseId);
    }

    @PostMapping("/cases/{caseId}/chat")
    public ChatAnswer chat(@PathVariable String caseId, @Valid @RequestBody ChatRequest request) {
        return chat.chat(caseId, request.question(), request.mode());
    }

    @PostMapping("/cases/{caseId}/review")
    public ResponseEntity<ReviewOutcome> review(@PathVariable String caseId,
                                                @Valid @RequestBody ReviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.review(caseId, request));
    }

    @GetMapping("/audit/verify")
    public Map<String, Object> verifyAudit() {
        return Map.of("chainValid", audit.verifyChain());
    }
}
