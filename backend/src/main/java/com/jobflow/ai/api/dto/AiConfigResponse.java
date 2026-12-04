package com.jobflow.ai.api.dto;

import java.time.Instant;

public record AiConfigResponse(boolean configured, String endpoint, String model, boolean enabled,
        boolean hasApiKey, String lastTestStatus, Instant lastTestedAt, Instant updatedAt) {
}
