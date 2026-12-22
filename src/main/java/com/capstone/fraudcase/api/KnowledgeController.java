package com.capstone.fraudcase.api;

import com.capstone.fraudcase.api.CaseRequests.IngestDocumentRequest;
import com.capstone.fraudcase.domain.FraudCaseContext.RetrievalResult;
import com.capstone.fraudcase.knowledge.PolicyKnowledgeService;
import com.capstone.fraudcase.knowledge.PolicyKnowledgeService.DocumentReport;
import com.capstone.fraudcase.knowledge.PolicyKnowledgeService.IngestReport;
import com.capstone.fraudcase.persistence.KnowledgeDocumentEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Policy-owner endpoints. Without a body, re-ingests the approved classpath knowledge pack; with a body, ingests one
 * approved synthetic Markdown document (headers are validated; status must be TRAINING_ONLY).
 */
@RestController
@RequestMapping("/api/knowledge")
@Validated
public class KnowledgeController {

    private final PolicyKnowledgeService knowledge;

    public KnowledgeController(PolicyKnowledgeService knowledge) {
        this.knowledge = knowledge;
    }

    @PostMapping("/ingest")
    public Object ingest(@Valid @RequestBody(required = false) IngestDocumentRequest request) {
        if (request == null) {
            return knowledge.ingestApprovedLocations();
        }
        DocumentReport report = knowledge.ingest(request.source(), request.content());
        return new IngestReport(knowledge.embeddingModelName(), 1, report.chunksIndexed(), List.of(report));
    }

    @GetMapping("/search")
    public RetrievalResult search(@RequestParam @NotBlank @Size(max = 500) String q,
                                  @RequestParam(required = false) @Min(1) @Max(20) Integer topK,
                                  @RequestParam(required = false) @DecimalMin("0.0") @DecimalMax("1.0")
                                  Double threshold) {
        if (topK == null && threshold == null) {
            return knowledge.search(q);
        }
        return knowledge.search(q, topK != null ? topK : 4, threshold != null ? threshold : 0.72);
    }

    @GetMapping("/documents")
    public List<KnowledgeDocumentEntity> documents() {
        return knowledge.documents();
    }
}
