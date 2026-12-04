package com.jobflow.mock.api.dto;

import java.time.Instant;
import java.util.List;

public record MockSessionDetailResponse(Long id, String status, Instant startedAt,
        Instant endedAt, int answeredCount, String feedbackStatus, String reportStatus,
        Instant createdAt, List<MockMessageResponse> messages, MockTextResponse feedback,
        MockTextResponse report, Long feedbackTaskId, Long reportTaskId, Instant updatedAt) {
}
