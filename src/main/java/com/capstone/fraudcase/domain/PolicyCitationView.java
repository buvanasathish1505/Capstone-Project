package com.capstone.fraudcase.domain;

public record PolicyCitationView(String source, String section, String chunkId, String documentId, String version,
                                 Double score) {
}
