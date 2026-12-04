package com.jobflow.questionbank.api.dto;

import java.time.Instant;

public record WrongItemResponse(Long id, Long questionId, String examCode, String category,
        String questionText, Instant createdAt) {
}
