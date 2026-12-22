package com.capstone.fraudcase.domain;

import java.time.Instant;

public record SlaResult(String queue, Instant targetAt, long targetHours, String explanation) {
}
