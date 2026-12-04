package com.jobflow.ai.api.dto;

import java.time.Instant;

public record AiTaskResponse(Long id, String taskType, String targetType, Long targetId,
        Long projectId, String status, String errorCode, String errorMessage, Instant createdAt,
        Instant updatedAt, Instant startedAt, Instant finishedAt) {
}
