package com.jobflow.questionbank.api.dto;

import java.util.List;

public record QuestionBankSummaryResponse(List<QuestionBankSummaryItemResponse> items) {
}
