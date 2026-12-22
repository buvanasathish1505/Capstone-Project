package com.capstone.fraudcase.knowledge;

import com.capstone.fraudcase.config.CapstoneProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** In-memory vector store (Spring AI SimpleVectorStore). Chroma persistence is optional and not implemented. */
@Configuration
public class KnowledgeConfig {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeConfig.class);

    public record PolicyEmbedding(EmbeddingModel model, String name) {
    }

    @Bean
    PolicyEmbedding policyEmbedding(CapstoneProperties properties, ObjectProvider<EmbeddingModel> configured,
                                    org.springframework.core.env.Environment env) {
        String provider = properties.getEmbedding().getProvider();
        if ("local".equalsIgnoreCase(provider)) {
            int dims = properties.getEmbedding().getLocalDimensions();
            log.info("Policy embeddings: local hashing model ({} dims, offline)", dims);
            return new PolicyEmbedding(new LocalHashingEmbeddingModel(dims), "local-hashing-" + dims);
        }
        EmbeddingModel model = configured.getIfAvailable();
        if (model == null) {
            throw new IllegalStateException("capstone.embedding.provider=" + provider
                    + " but no Spring AI EmbeddingModel is configured");
        }
        String name = "ollama:" + env.getProperty("spring.ai.ollama.embedding.options.model", "nomic-embed-text");
        log.info("Policy embeddings: {}", name);
        return new PolicyEmbedding(model, name);
    }

    @Bean
    VectorStore policyVectorStore(PolicyEmbedding embedding) {
        return SimpleVectorStore.builder(embedding.model()).build();
    }
}
