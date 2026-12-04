package com.jobflow.questionbank.api.dto;

public record CategoryPracticeStatResponse(String examCode, String category, long totalQuestions,
        long practicedQuestions, long unseenQuestions, double coverageRate, long totalAnswers,
        long correctAnswers, double accuracyRate) {
}
