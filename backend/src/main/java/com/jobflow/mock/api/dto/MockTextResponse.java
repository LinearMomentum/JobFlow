package com.jobflow.mock.api.dto;

import java.time.Instant;

public record MockTextResponse(String content, Instant generatedAt, Instant updatedAt) {
}
