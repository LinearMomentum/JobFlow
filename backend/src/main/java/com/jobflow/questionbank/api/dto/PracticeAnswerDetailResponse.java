package com.jobflow.questionbank.api.dto;

import java.time.Instant;

public record PracticeAnswerDetailResponse(Long questionId, String category, String sourceSection,
        String questionText, String selectedAnswer, String selectedOptionText, String correctAnswer,
        String correctOptionText, boolean correct, Instant answeredAt) {
}
