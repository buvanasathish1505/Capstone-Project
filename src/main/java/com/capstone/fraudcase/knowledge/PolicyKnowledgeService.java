package com.capstone.fraudcase.knowledge;

import com.capstone.fraudcase.application.AuditService;
import com.capstone.fraudcase.application.PrivacyGuard;
import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.domain.Enums.ActorType;
import com.capstone.fraudcase.domain.FraudCaseContext.RetrievalResult;
import com.capstone.fraudcase.domain.Hashing;
import com.capstone.fraudcase.domain.PolicyChunk;
import com.capstone.fraudcase.knowledge.KnowledgeConfig.PolicyEmbedding;
import com.capstone.fraudcase.knowledge.PolicyDocumentParser.ParsedChunk;
import com.capstone.fraudcase.knowledge.PolicyDocumentParser.ParsedDocument;
import com.capstone.fraudcase.persistence.KnowledgeDocumentEntity;
import com.capstone.fraudcase.persistence.KnowledgeDocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Ingests approved synthetic policy documents into the vector store and retrieves cited chunks. */
@Service
public class PolicyKnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(PolicyKnowledgeService.class);
    private static final Pattern SOURCE_NAME = Pattern.compile("^[a-z0-9][a-z0-9-]{1,60}\\.md$");

    private final VectorStore vectorStore;
    private final PolicyEmbedding embedding;
    private final KnowledgeDocumentRepository documents;
    private final AuditService audit;
    private final PrivacyGuard privacyGuard;
    private final CapstoneProperties properties;
    private final Clock clock;
    private final Map<String, List<String>> chunkIdsByDocument = new ConcurrentHashMap<>();
    private final Map<String, PolicyChunk> chunksById = new ConcurrentHashMap<>();
    private volatile String lastIngestError;

    public PolicyKnowledgeService(VectorStore vectorStore, PolicyEmbedding embedding,
                                  KnowledgeDocumentRepository documents, AuditService audit,
                                  PrivacyGuard privacyGuard, CapstoneProperties properties, Clock clock) {
        this.vectorStore = vectorStore;
        this.embedding = embedding;
        this.documents = documents;
        this.audit = audit;
        this.privacyGuard = privacyGuard;
        this.properties = properties;
        this.clock = clock;
    }

    public record DocumentReport(String source, String documentId, String version, int chunksIndexed,
                                 List<String> quarantinedChunks, boolean replacedPreviousVersion, String error) {
    }

    public record IngestReport(String embeddingModel, int documents, int chunksIndexed, List<DocumentReport> details) {
    }

    /** Rebuilds the index from the configured approved locations only. */
    public synchronized IngestReport ingestApprovedLocations() {
        List<DocumentReport> reports = new ArrayList<>();
        var resolver = new PathMatchingResourcePatternResolver();
        for (String location : properties.getKnowledge().getApprovedLocations()) {
            try {
                Resource[] resources = resolver.getResources(location);
                java.util.Arrays.sort(resources, Comparator.comparing(Resource::getFilename));
                for (Resource r : resources) {
                    String content = r.getContentAsString(StandardCharsets.UTF_8);
                    reports.add(ingest(r.getFilename(), content));
                }
            } catch (IOException e) {
                reports.add(new DocumentReport(location, null, null, 0, List.of(), false,
                        "Cannot read approved location: " + e.getMessage()));
            }
        }
        IngestReport report = new IngestReport(embedding.name(), reports.size(),
                reports.stream().mapToInt(DocumentReport::chunksIndexed).sum(), reports);
        audit.append(null, "KNOWLEDGE_INGESTED", ActorType.SYSTEM, "policy-knowledge-service",
                "Indexed " + report.chunksIndexed() + " chunks from " + report.documents() + " approved documents using "
                        + embedding.name(), report.toString());
        return report;
    }

    /** Ingests a single approved document (e.g. a new version). Replaces any stale chunks of the same documentId. */
    public synchronized DocumentReport ingest(String source, String content) {
        if (source == null || !SOURCE_NAME.matcher(source).matches()) {
            throw new IllegalArgumentException("source must be a simple lowercase .md file name");
        }
        ParsedDocument doc = PolicyDocumentParser.parse(source, content);
        if (privacyGuard.containsPii(content)) {
            throw new IllegalArgumentException(source + ": document appears to contain PII; only synthetic content "
                    + "is approved");
        }
        List<Document> vectors = new ArrayList<>();
        List<String> quarantined = new ArrayList<>();
        List<PolicyChunk> accepted = new ArrayList<>();
        for (ParsedChunk chunk : doc.chunks()) {
            if (!privacyGuard.injectionIndicators(chunk.text()).isEmpty()) {
                quarantined.add(chunk.chunkId());
                continue;
            }
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("chunkId", chunk.chunkId());
            metadata.put("documentId", doc.documentId());
            metadata.put("version", doc.version());
            metadata.put("effectiveDate", doc.header().get("effectiveDate"));
            metadata.put("owner", doc.header().get("owner"));
            metadata.put("status", doc.header().get("status"));
            metadata.put("source", source);
            metadata.put("section", chunk.section());
            metadata.put("sectionTitle", chunk.sectionTitle());
            String text = doc.title() + " - " + chunk.section() + " " + chunk.sectionTitle() + "\n" + chunk.text();
            vectors.add(Document.builder().id(chunk.chunkId()).text(text).metadata(metadata).build());
            accepted.add(new PolicyChunk(chunk.chunkId(), doc.documentId(), doc.version(), source, chunk.section(),
                    chunk.sectionTitle(), 0.0, chunk.text()));
        }
        List<String> previous = chunkIdsByDocument.remove(doc.documentId());
        boolean replaced = previous != null && !previous.isEmpty();
        if (replaced) {
            vectorStore.delete(previous);
            previous.forEach(chunksById::remove);
        }
        try {
            if (!vectors.isEmpty()) {
                vectorStore.add(vectors);
            }
            lastIngestError = null;
        } catch (RuntimeException e) {
            lastIngestError = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.warn("Embedding/indexing failed for {}: {}", source, lastIngestError);
            return new DocumentReport(source, doc.documentId(), doc.version(), 0, quarantined, replaced,
                    "Embedding model unavailable; document not indexed");
        }
        chunkIdsByDocument.put(doc.documentId(), accepted.stream().map(PolicyChunk::chunkId).toList());
        accepted.forEach(c -> chunksById.put(c.chunkId(), c));

        KnowledgeDocumentEntity entity = documents.findById(doc.documentId()).orElseGet(KnowledgeDocumentEntity::new);
        entity.setDocumentId(doc.documentId());
        entity.setVersion(doc.version());
        entity.setStatus(doc.header().get("status"));
        entity.setOwner(doc.header().get("owner"));
        entity.setEffectiveDate(doc.header().get("effectiveDate"));
        entity.setSource(source);
        entity.setContentHash(Hashing.sha256(content));
        entity.setChunkCount(accepted.size());
        entity.setIngestedAt(clock.instant());
        documents.save(entity);
        if (!quarantined.isEmpty()) {
            audit.append(null, "KNOWLEDGE_CHUNK_QUARANTINED", ActorType.SYSTEM, "policy-knowledge-service",
                    source + ": instruction-like content excluded from index " + quarantined, String.join(",",
                            quarantined));
        }
        return new DocumentReport(source, doc.documentId(), doc.version(), accepted.size(), quarantined, replaced,
                null);
    }

    public RetrievalResult search(String query) {
        return search(query, properties.getRetrieval().getTopK(), properties.getRetrieval().getSimilarityThreshold());
    }

    public RetrievalResult search(String query, int topK, double threshold) {
        if (chunksById.isEmpty()) {
            return new RetrievalResult(query, List.of(), threshold, topK, false,
                    "Policy index is empty" + (lastIngestError != null ? " (" + lastIngestError + ")" : ""));
        }
        try {
            List<Document> hits = vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(topK)
                    .similarityThreshold(threshold).build());
            List<PolicyChunk> chunks = hits.stream().map(this::toChunk).toList();
            return new RetrievalResult(query, chunks, threshold, topK, true, null);
        } catch (RuntimeException e) {
            log.warn("Policy retrieval failed: {}", e.toString());
            return new RetrievalResult(query, List.of(), threshold, topK, false,
                    "Policy retrieval unavailable (" + e.getClass().getSimpleName() + ")");
        }
    }

    /** Runs several queries and merges results by best score, keeping Top-K overall. */
    public RetrievalResult searchAll(List<String> queries) {
        int topK = properties.getRetrieval().getTopK();
        double threshold = properties.getRetrieval().getSimilarityThreshold();
        Map<String, PolicyChunk> best = new LinkedHashMap<>();
        String unavailable = null;
        for (String q : queries) {
            RetrievalResult r = search(q, topK, threshold);
            if (!r.available()) {
                unavailable = r.unavailableReason();
                continue;
            }
            for (PolicyChunk c : r.chunks()) {
                best.merge(c.chunkId(), c, (a, b) -> a.score() >= b.score() ? a : b);
            }
        }
        List<PolicyChunk> merged = best.values().stream()
                .sorted(Comparator.comparingDouble(PolicyChunk::score).reversed()).limit(topK).toList();
        boolean available = unavailable == null || !merged.isEmpty();
        return new RetrievalResult(String.join(" | ", queries), merged, threshold, topK, available,
                available ? null : unavailable);
    }

    public Optional<PolicyChunk> chunk(String chunkId) {
        return Optional.ofNullable(chunksById.get(chunkId));
    }

    public int indexedChunkCount() {
        return chunksById.size();
    }

    public String embeddingModelName() {
        return embedding.name();
    }

    public List<KnowledgeDocumentEntity> documents() {
        return documents.findAll();
    }

    public String lastIngestError() {
        return lastIngestError;
    }

    private PolicyChunk toChunk(Document d) {
        Map<String, Object> m = d.getMetadata();
        String chunkId = String.valueOf(m.get("chunkId"));
        PolicyChunk stored = chunksById.get(chunkId);
        double score = d.getScore() == null ? 0.0 : Math.round(d.getScore() * 1000) / 1000.0;
        String text = stored != null ? stored.text() : d.getText();
        return new PolicyChunk(chunkId, String.valueOf(m.get("documentId")), String.valueOf(m.get("version")),
                String.valueOf(m.get("source")), String.valueOf(m.get("section")),
                String.valueOf(m.get("sectionTitle")), score, text);
    }
}
