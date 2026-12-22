package com.capstone.fraudcase.knowledge;

import com.capstone.fraudcase.domain.Hashing;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Offline, deterministic embedding model (hashed unigram + bigram term frequencies, L2-normalised). Used by tests and
 * the offline profile so retrieval works without any model endpoint. Not a semantic model: thresholds must be tuned
 * separately from the Ollama embedding model.
 */
public class LocalHashingEmbeddingModel implements EmbeddingModel {

    private static final Set<String> STOP_WORDS = Set.of("the", "a", "an", "and", "or", "of", "to", "in", "on", "for",
            "is", "are", "be", "with", "by", "at", "as", "it", "this", "that", "from", "must", "should", "not", "no",
            "any", "all", "if", "when", "where", "into", "per", "only", "do", "does", "can", "has", "have", "was");

    private final int dimensions;

    public LocalHashingEmbeddingModel(int dimensions) {
        this.dimensions = dimensions;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> embeddings = new ArrayList<>();
        int i = 0;
        for (String text : request.getInstructions()) {
            embeddings.add(new Embedding(vector(text), i++));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return vector(document.getText());
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    float[] vector(String text) {
        float[] v = new float[dimensions];
        List<String> tokens = tokens(text);
        for (int i = 0; i < tokens.size(); i++) {
            add(v, tokens.get(i), 1.0f);
            if (i + 1 < tokens.size()) {
                add(v, tokens.get(i) + "_" + tokens.get(i + 1), 0.5f);
            }
        }
        double norm = 0;
        for (float f : v) {
            norm += f * f;
        }
        norm = Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < v.length; i++) {
                v[i] = (float) (v[i] / norm);
            }
        }
        return v;
    }

    private void add(float[] v, String token, float weight) {
        byte[] h = Hashing.sha256Bytes(token);
        int idx = Math.floorMod(((h[0] & 0xFF) << 16) | ((h[1] & 0xFF) << 8) | (h[2] & 0xFF), dimensions);
        v[idx] += weight;
    }

    private static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) {
            return out;
        }
        for (String raw : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (raw.length() < 2 || STOP_WORDS.contains(raw)) {
                continue;
            }
            String t = raw;
            if (t.endsWith("ies") && t.length() > 4) {
                t = t.substring(0, t.length() - 3) + "y";
            } else if (t.endsWith("s") && !t.endsWith("ss") && t.length() > 3) {
                t = t.substring(0, t.length() - 1);
            }
            out.add(t);
        }
        return out;
    }
}
