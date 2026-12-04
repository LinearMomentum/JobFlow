package com.jobflow.questionbank.api.dto;

import java.util.List;

public record PracticeSessionDetailResponse(PracticeSessionSummaryResponse session,
        List<PracticeAnswerDetailResponse> answers) {
}
