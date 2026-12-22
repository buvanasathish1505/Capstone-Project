package com.capstone.fraudcase.knowledge;

import com.capstone.fraudcase.config.CapstoneProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Ingests the approved knowledge pack when the application is ready; failures leave the app up (RAG abstains). */
@Component
public class KnowledgeStartup {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeStartup.class);

    private final PolicyKnowledgeService knowledge;
    private final CapstoneProperties properties;

    public KnowledgeStartup(PolicyKnowledgeService knowledge, CapstoneProperties properties) {
        this.knowledge = knowledge;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ingest() {
        if (!properties.getKnowledge().isIngestOnStartup()) {
            return;
        }
        try {
            var report = knowledge.ingestApprovedLocations();
            log.info("Knowledge pack ingested: {} documents, {} chunks, embedding {}", report.documents(),
                    report.chunksIndexed(), report.embeddingModel());
        } catch (RuntimeException e) {
            log.warn("Knowledge ingestion at startup failed; retrieval will abstain until re-ingested: {}",
                    e.toString());
        }
    }
}
