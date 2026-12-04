package com.jobflow.questionbank.api.dto;

import java.time.Instant;

public record PracticeSessionSummaryResponse(Long id, String examCode, String mode,
        String category, String status, Instant startedAt, Instant endedAt, int requestedLimit,
        int questionCount, long answeredCount, long correctCount, double accuracy) {
}
