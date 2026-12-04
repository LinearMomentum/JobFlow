package com.jobflow.project.api.dto;

import java.time.Instant;

public record AiRecordSummaryResponse(Instant lastUpdatedAt, long count) {
}
