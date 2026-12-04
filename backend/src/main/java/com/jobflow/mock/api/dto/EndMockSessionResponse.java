package com.jobflow.mock.api.dto;

public record EndMockSessionResponse(MockSessionSummaryResponse session, Long feedbackTaskId,
        String noticeCode) {

    public static final String NOTICE_ZERO_ANSWER = "ZERO_ANSWER_SESSION";
}
