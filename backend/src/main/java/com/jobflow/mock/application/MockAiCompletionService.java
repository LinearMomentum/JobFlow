package com.jobflow.mock.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import com.jobflow.ai.application.AiTaskService;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.mock.domain.MockFeedback;
import com.jobflow.mock.domain.MockMessage;
import com.jobflow.mock.domain.MockReport;
import com.jobflow.mock.domain.MockSession;
import com.jobflow.mock.infrastructure.MockFeedbackJpaRepository;
import com.jobflow.mock.infrastructure.MockMessageJpaRepository;
import com.jobflow.mock.infrastructure.MockReportJpaRepository;
import com.jobflow.mock.infrastructure.MockSessionJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * M6 AI 结果落库：业务结果与任务成功状态在同一事务内提交。
 */
@Service
public class MockAiCompletionService {

    private static final int MAX_QUESTION_LENGTH = 20_000;
    private static final int MAX_TEXT_LENGTH = 100_000;

    private final MockSessionJpaRepository sessionRepository;
    private final MockMessageJpaRepository messageRepository;
    private final MockFeedbackJpaRepository feedbackRepository;
    private final MockReportJpaRepository reportRepository;
    private final AiTaskService aiTaskService;
    private final Clock clock;

    public MockAiCompletionService(MockSessionJpaRepository sessionRepository,
            MockMessageJpaRepository messageRepository,
            MockFeedbackJpaRepository feedbackRepository, MockReportJpaRepository reportRepository,
            AiTaskService aiTaskService, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.feedbackRepository = feedbackRepository;
        this.reportRepository = reportRepository;
        this.aiTaskService = aiTaskService;
        this.clock = clock;
    }

    @Transactional
    public MockMessage saveQuestion(long sessionId, String result) {
        MockSession session = requireSession(sessionId);
        if (session.isEnded()) {
            throw new BusinessException(ErrorCode.MOCK_SESSION_ENDED);
        }
        String content = requireResult(result, MAX_QUESTION_LENGTH);
        MockMessage last = messageRepository
                .findTopByMockSessionIdOrderBySortOrderDesc(sessionId).orElse(null);
        if (last != null && last.isQuestion()) {
            throw new BusinessException(ErrorCode.MOCK_QUESTION_ALREADY_PENDING);
        }
        int sortOrder = last == null ? 1 : last.getSortOrder() + 1;
        MockMessage saved = messageRepository.save(
                MockMessage.question(sessionId, sortOrder, content));
        session.touch(Instant.now(clock));
        sessionRepository.save(session);
        return saved;
    }

    @Transactional
    public List<MockMessage> applyTranslations(long sessionId, List<Long> messageIds,
            List<String> translations) {
        MockSession session = requireSession(sessionId);
        for (int index = 0; index < messageIds.size() && index < translations.size(); index++) {
            MockMessage message = messageRepository
                    .findByIdAndMockSessionId(messageIds.get(index), sessionId).orElse(null);
            if (message != null && message.isAnswer()) {
                message.updateTranslation(translations.get(index));
                messageRepository.save(message);
            }
        }
        session.touch(Instant.now(clock));
        sessionRepository.save(session);
        return messageRepository.findByMockSessionIdOrderBySortOrderAscIdAsc(sessionId);
    }

    @Transactional
    public void completeFeedback(long taskId, long sessionId, String result) {
        if (!aiTaskService.isRunning(taskId)) {
            return;
        }
        MockSession session = requireSession(sessionId);
        String content = requireResult(result, MAX_TEXT_LENGTH);
        Instant now = Instant.now(clock);
        MockFeedback feedback = feedbackRepository.findByMockSessionId(sessionId)
                .orElseGet(() -> MockFeedback.create(sessionId, content, now));
        feedback.regenerate(content, now);
        feedbackRepository.save(feedback);
        aiTaskService.markSucceeded(taskId);
        if (!reportRepository.existsByMockSessionId(sessionId)) {
            aiTaskService.createMockTask(AiTask.TYPE_MOCK_REPORT, sessionId);
        }
        session.touch(now);
        sessionRepository.save(session);
    }

    @Transactional
    public void completeReport(long taskId, long sessionId, String result) {
        if (!aiTaskService.isRunning(taskId)) {
            return;
        }
        MockSession session = requireSession(sessionId);
        String content = requireResult(result, MAX_TEXT_LENGTH);
        Instant now = Instant.now(clock);
        MockReport report = reportRepository.findByMockSessionId(sessionId)
                .orElseGet(() -> MockReport.create(sessionId, content, now));
        report.regenerate(content, now);
        reportRepository.save(report);
        aiTaskService.markSucceeded(taskId);
        session.touch(now);
        sessionRepository.save(session);
    }

    private MockSession requireSession(long sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private String requireResult(String result, int maxLength) {
        if (result == null || result.isBlank()) {
            throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 返回内容为空");
        }
        String trimmed = result.trim();
        if (trimmed.length() > maxLength) {
            throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 返回内容过长");
        }
        return trimmed;
    }
}
