package com.jobflow.mock.application;

import com.jobflow.common.query.MockSessionTaskQuery;
import com.jobflow.mock.infrastructure.MockFeedbackJpaRepository;
import com.jobflow.mock.infrastructure.MockSessionJpaRepository;
import org.springframework.stereotype.Component;

@Component
public class MockSessionTaskAdapter implements MockSessionTaskQuery {

    private final MockSessionJpaRepository sessionRepository;
    private final MockFeedbackJpaRepository feedbackRepository;

    public MockSessionTaskAdapter(MockSessionJpaRepository sessionRepository,
            MockFeedbackJpaRepository feedbackRepository) {
        this.sessionRepository = sessionRepository;
        this.feedbackRepository = feedbackRepository;
    }

    @Override
    public boolean exists(long sessionId) {
        return sessionRepository.existsById(sessionId);
    }

    @Override
    public boolean isEnded(long sessionId) {
        return sessionRepository.findById(sessionId)
                .map(session -> session.isEnded())
                .orElse(false);
    }

    @Override
    public boolean hasFeedback(long sessionId) {
        return feedbackRepository.existsByMockSessionId(sessionId);
    }
}
