package com.jobflow.interview.api.dto;

import java.time.Instant;

public record QaTranslationResponse(String jpQuestionText, String jpAnswerText,
        Instant updatedAt) {
}
