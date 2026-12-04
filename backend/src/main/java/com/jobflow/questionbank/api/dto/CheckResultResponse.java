package com.jobflow.questionbank.api.dto;

public record CheckResultResponse(boolean correct, String correctAnswer, String explanation,
        String aiExplanation, Long wrongItemId) {
}
