package com.capstone.fraudcase.tools;

import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.domain.Hashing;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

/**
 * Deterministic synthetic data. Values are derived from SHA-256(seed | namespace | masked reference), so the same
 * reference always yields the same signals. A small curated fixture file pins the named demo references used by
 * the sample cases so each classification can be demonstrated reproducibly.
 */
@Component
public class SyntheticDataSource {

    private final JsonNode fixtures;
    private final String seed;

    public SyntheticDataSource(ObjectMapper mapper, CapstoneProperties properties) throws IOException {
        try (InputStream in = new ClassPathResource("mock-data/fixtures.json").getInputStream()) {
            this.fixtures = mapper.readTree(in);
        }
        this.seed = properties.getTools().getDeterministicSeed();
    }

    public Optional<JsonNode> fixture(String namespace, String ref) {
        JsonNode node = fixtures.path(namespace).path(ref);
        return node.isMissingNode() ? Optional.empty() : Optional.of(node);
    }

    /** Returns a stable unsigned byte (0..255) at {@code index} for the given reference. */
    public int stableByte(String namespace, String ref, int index) {
        byte[] hash = Hashing.sha256Bytes(seed + "|" + namespace + "|" + ref);
        return hash[index % hash.length] & 0xFF;
    }

    public String seed() {
        return seed;
    }
}
