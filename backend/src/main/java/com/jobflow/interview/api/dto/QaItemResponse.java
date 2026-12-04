package com.jobflow.interview.api.dto;

import java.time.Instant;

public record QaItemResponse(Long id, String questionText, String answerText, int sortOrder,
        QaTranslationResponse translation, Instant createdAt, Instant updatedAt) {
}
