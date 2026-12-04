package com.jobflow.questionbank.api.dto;

public record ExamPracticeStatResponse(String examCode, long totalQuestions,
        long practicedQuestions, long unseenQuestions, double coverageRate, long totalAnswers,
        long correctAnswers, double accuracyRate) {
}
