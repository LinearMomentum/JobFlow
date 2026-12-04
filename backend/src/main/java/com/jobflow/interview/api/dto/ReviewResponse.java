package com.jobflow.interview.api.dto;

import java.time.Instant;

public record ReviewResponse(Long roundId, String content, Instant generatedAt, Instant updatedAt) {
}
