package com.capstone.fraudcase.config;

import com.capstone.fraudcase.application.AuditService;
import com.capstone.fraudcase.knowledge.PolicyKnowledgeService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.HttpURLConnection;
import java.net.URI;

/** Health contributors for the knowledge index, audit chain and (when used) the local model endpoint. */
@Configuration
public class DependencyHealth {

    @Bean
    HealthIndicator knowledgeIndex(PolicyKnowledgeService knowledge) {
        return () -> {
            int chunks = knowledge.indexedChunkCount();
            Health.Builder b = chunks > 0 ? Health.up() : Health.status("DEGRADED");
            return b.withDetail("indexedChunks", chunks).withDetail("embeddingModel", knowledge.embeddingModelName())
                    .withDetail("behaviourWhenEmpty", "retrieval abstains; manual review").build();
        };
    }

    @Bean
    HealthIndicator auditChain(AuditService audit) {
        return () -> audit.verifyChain() ? Health.up().withDetail("appendOnly", true).build()
                : Health.down().withDetail("chainValid", false).build();
    }

    @Bean
    HealthIndicator modelEndpoint(CapstoneProperties properties,
                                  @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String baseUrl,
                                  @Value("${spring.ai.ollama.chat.options.model:unknown}") String model) {
        return () -> {
            Health.Builder b;
            try {
                HttpURLConnection con = (HttpURLConnection) URI.create(baseUrl + "/api/tags").toURL().openConnection();
                con.setConnectTimeout(800);
                con.setReadTimeout(800);
                b = con.getResponseCode() == 200 ? Health.up() : Health.status("DEGRADED");
                con.disconnect();
            } catch (Exception e) {
                b = Health.status("DEGRADED").withDetail("fallback", "rules mode / manual review");
            }
            return b.withDetail("provider", "ollama (local)").withDetail("model", model)
                    .withDetail("defaultMode", properties.getProcessorMode()).build();
        };
    }
}
