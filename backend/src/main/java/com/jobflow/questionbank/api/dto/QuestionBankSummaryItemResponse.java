package com.jobflow.questionbank.api.dto;

public record QuestionBankSummaryItemResponse(String examCode, long questionCount,
        long wrongCount) {
}
