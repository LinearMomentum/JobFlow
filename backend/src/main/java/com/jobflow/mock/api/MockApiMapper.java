package com.jobflow.mock.api;

import com.jobflow.mock.api.dto.MockMessageResponse;
import com.jobflow.mock.api.dto.MockSessionSummaryResponse;
import com.jobflow.mock.api.dto.MockTextResponse;
import com.jobflow.mock.domain.MockFeedback;
import com.jobflow.mock.domain.MockMessage;
import com.jobflow.mock.domain.MockReport;
import com.jobflow.mock.domain.MockSession;

public final class MockApiMapper {

    private MockApiMapper() {
    }

    public static MockMessageResponse toMessage(MockMessage message) {
        return new MockMessageResponse(message.getId(), message.getMessageType(),
                message.getContent(), message.getTranslatedText(), message.getSortOrder(),
                message.getCreatedAt(), message.getUpdatedAt());
    }

    public static MockTextResponse toFeedback(MockFeedback feedback) {
        return feedback == null ? null : new MockTextResponse(feedback.getContent(),
                feedback.getGeneratedAt(), feedback.getUpdatedAt());
    }

    public static MockTextResponse toReport(MockReport report) {
        return report == null ? null : new MockTextResponse(report.getContent(),
                report.getGeneratedAt(), report.getUpdatedAt());
    }

    public static MockSessionSummaryResponse toSummary(MockSession session, int answeredCount,
            String feedbackStatus, String reportStatus) {
        return new MockSessionSummaryResponse(session.getId(), session.getStatus(),
                session.getStartedAt(), session.getEndedAt(), answeredCount, feedbackStatus,
                reportStatus, session.getCreatedAt());
    }
}
