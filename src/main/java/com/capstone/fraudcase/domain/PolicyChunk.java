package com.capstone.fraudcase.domain;

/** A retrieved policy passage with source metadata and similarity score. */
public record PolicyChunk(String chunkId, String documentId, String version, String source, String section,
                          String sectionTitle, double score, String text) {
}
