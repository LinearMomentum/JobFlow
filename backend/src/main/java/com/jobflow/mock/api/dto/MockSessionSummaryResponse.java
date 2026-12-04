package com.jobflow.mock.api.dto;

import java.time.Instant;

public record MockSessionSummaryResponse(Long id, String status, Instant startedAt,
        Instant endedAt, int answeredCount, String feedbackStatus, String reportStatus,
        Instant createdAt) {
}
