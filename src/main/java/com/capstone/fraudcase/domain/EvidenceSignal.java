package com.capstone.fraudcase.domain;

import com.capstone.fraudcase.domain.Enums.Severity;

/**
 * One material, provenance-tagged signal observed by a tool.
 *
 * @param type     machine-readable signal code, e.g. NEW_DEVICE
 * @param value    short human-readable value
 * @param severity severity band
 * @param source   tool (provenance) that produced the signal
 * @param traceId  tool trace that produced the signal
 */
public record EvidenceSignal(String type, String value, Severity severity, String source, String traceId) {
}
