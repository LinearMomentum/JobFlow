package com.jobflow.mock.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import com.jobflow.ai.application.AiInvocationService;
import com.jobflow.ai.application.AiTaskService;
import com.jobflow.ai.context.MockInterviewContextBuilder;
import com.jobflow.ai.context.MockInterviewContextBuilder.MockQa;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.AiAvailabilityQuery;
import com.jobflow.common.query.InterviewReviewHistoryQuery;
import com.jobflow.common.web.PageResponse;
import com.jobflow.mock.api.MockApiMapper;
import com.jobflow.mock.api.dto.EndMockSessionResponse;
import com.jobflow.mock.api.dto.MockMessageResponse;
import com.jobflow.mock.api.dto.MockSessionDetailResponse;
import com.jobflow.mock.api.dto.MockSessionSummaryResponse;
import com.jobflow.mock.api.dto.MockTextResponse;
import com.jobflow.mock.domain.MockFeedback;
import com.jobflow.mock.domain.MockMessage;
import com.jobflow.mock.domain.MockReport;
import com.jobflow.mock.domain.MockSession;
import com.jobflow.mock.infrastructure.MockFeedbackJpaRepository;
import com.jobflow.mock.infrastructure.MockMessageJpaRepository;
import com.jobflow.mock.infrastructure.MockReportJpaRepository;
import com.jobflow.mock.infrastructure.MockSessionJpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * M6 模拟面试：会话、逐题问答、点评/报告与日语翻译。
 */
@Service
public class MockSessionService {

    public static final String GENERATED_NOT_STARTED = "not_started";
    public static final String GENERATED_GENERATING = "generating";
    public static final String GENERATED_GENERATED = "generated";
    public static final String GENERATED_FAILED = "failed";

    private static final int MAX_ANSWER_LENGTH = 20_000;
    private static final int MAX_TEXT_LENGTH = 100_000;
    private static final String ZERO_ANSWER_FEEDBACK = "本次模拟面试未作答，暂无有效点评。";
    private static final String ZERO_ANSWER_REPORT = "本次模拟面试未作答，未生成总结报告。";

    private final MockSessionJpaRepository sessionRepository;
    private final MockMessageJpaRepository messageRepository;
    private final MockFeedbackJpaRepository feedbackRepository;
    private final MockReportJpaRepository reportRepository;
    private final InterviewReviewHistoryQuery reviewHistoryQuery;
    private final AiAvailabilityQuery aiAvailabilityQuery;
    private final AiTaskService aiTaskService;
    private final MockInterviewContextBuilder contextBuilder;
    private final AiInvocationService aiInvocationService;
    private final MockAiCompletionService completionService;
    private final Clock clock;
    private final Set<String> aiLocks = ConcurrentHashMap.newKeySet();

    public MockSessionService(MockSessionJpaRepository sessionRepository,
            MockMessageJpaRepository messageRepository,
            MockFeedbackJpaRepository feedbackRepository, MockReportJpaRepository reportRepository,
            InterviewReviewHistoryQuery reviewHistoryQuery, AiAvailabilityQuery aiAvailabilityQuery,
            AiTaskService aiTaskService, MockInterviewContextBuilder contextBuilder,
            AiInvocationService aiInvocationService, MockAiCompletionService completionService,
            Clock clock) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.feedbackRepository = feedbackRepository;
        this.reportRepository = reportRepository;
        this.reviewHistoryQuery = reviewHistoryQuery;
        this.aiAvailabilityQuery = aiAvailabilityQuery;
        this.aiTaskService = aiTaskService;
        this.contextBuilder = contextBuilder;
        this.aiInvocationService = aiInvocationService;
        this.completionService = completionService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<MockSessionSummaryResponse> list(String status, int page, int pageSize) {
        String normalized = normalizeStatus(status);
        Pageable pageable = PageRequest.of(page - 1, pageSize,
                Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("id")));
        Page<MockSession> sessions = normalized == null
                ? sessionRepository.findAll(pageable)
                : sessionRepository.findByStatus(normalized, pageable);

        List<MockSession> content = sessions.getContent();
        List<Long> sessionIds = content.stream().map(MockSession::getId).toList();
        Map<Long, Integer> answerCounts = answerCounts(sessionIds);
        Set<Long> feedbackIds = feedbackRepository.findByMockSessionIdIn(sessionIds).stream()
                .map(MockFeedback::getMockSessionId)
                .collect(Collectors.toSet());
        Set<Long> reportIds = reportRepository.findByMockSessionIdIn(sessionIds).stream()
                .map(MockReport::getMockSessionId)
                .collect(Collectors.toSet());
        Map<Long, AiTask> latestFeedback = aiTaskService.findLatestMockTasks(sessionIds,
                AiTask.TYPE_MOCK_FEEDBACK);
        Map<Long, AiTask> latestReport = aiTaskService.findLatestMockTasks(sessionIds,
                AiTask.TYPE_MOCK_REPORT);

        List<MockSessionSummaryResponse> items = content.stream()
                .map(session -> {
                    long id = session.getId();
                    return MockApiMapper.toSummary(session,
                            answerCounts.getOrDefault(id, 0),
                            generationStatus(feedbackIds.contains(id), latestFeedback.get(id)),
                            generationStatus(reportIds.contains(id), latestReport.get(id)));
                })
                .toList();
        return PageResponse.of(items, page, pageSize, sessions.getTotalElements());
    }

    @Transactional(readOnly = true)
    public MockSessionDetailResponse get(long sessionId) {
        MockSession session = requireSession(sessionId);
        List<MockMessage> messages = messageRepository
                .findByMockSessionIdOrderBySortOrderAscIdAsc(sessionId);
        MockFeedback feedback = feedbackRepository.findByMockSessionId(sessionId).orElse(null);
        MockReport report = reportRepository.findByMockSessionId(sessionId).orElse(null);
        AiTask feedbackTask = aiTaskService
                .findLatestMockTask(sessionId, AiTask.TYPE_MOCK_FEEDBACK).orElse(null);
        AiTask reportTask = aiTaskService
                .findLatestMockTask(sessionId, AiTask.TYPE_MOCK_REPORT).orElse(null);
        int answeredCount = (int) messages.stream().filter(MockMessage::isAnswer).count();

        return new MockSessionDetailResponse(session.getId(), session.getStatus(),
                session.getStartedAt(), session.getEndedAt(), answeredCount,
                generationStatus(feedback != null, feedbackTask),
                generationStatus(report != null, reportTask),
                session.getCreatedAt(),
                messages.stream().map(MockApiMapper::toMessage).toList(),
                MockApiMapper.toFeedback(feedback), MockApiMapper.toReport(report),
                feedbackTask == null ? null : feedbackTask.getId(),
                reportTask == null ? null : reportTask.getId(),
                session.getUpdatedAt());
    }

    @Transactional
    public MockSessionSummaryResponse create() {
        if (reviewHistoryQuery.findRecentAll(1).isEmpty()) {
            throw new BusinessException(ErrorCode.MOCK_REVIEWS_REQUIRED);
        }
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        MockSession saved = sessionRepository.save(MockSession.start(Instant.now(clock)));
        return MockApiMapper.toSummary(saved, 0, GENERATED_NOT_STARTED, GENERATED_NOT_STARTED);
    }

    @Transactional
    public MockMessageResponse saveAnswer(long sessionId, String answerText) {
        MockSession session = requireSession(sessionId);
        requireInProgress(session);
        String content = requireText(answerText, MAX_ANSWER_LENGTH, "回答不能为空",
                "回答长度不能超过 " + MAX_ANSWER_LENGTH + " 个字符");

        MockMessage last = messageRepository
                .findTopByMockSessionIdOrderBySortOrderDesc(sessionId).orElse(null);
        if (last == null || !last.isQuestion()) {
            throw new BusinessException(ErrorCode.MOCK_ANSWER_OUT_OF_ORDER);
        }
        MockMessage saved = messageRepository.save(
                MockMessage.answer(sessionId, last.getSortOrder() + 1, content));
        session.touch(Instant.now(clock));
        sessionRepository.save(session);
        return MockApiMapper.toMessage(saved);
    }

    public MockMessageResponse generateQuestion(long sessionId) {
        MockSession session = requireSession(sessionId);
        requireInProgress(session);
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        MockMessage last = messageRepository
                .findTopByMockSessionIdOrderBySortOrderDesc(sessionId).orElse(null);
        if (last != null && last.isQuestion()) {
            throw new BusinessException(ErrorCode.MOCK_QUESTION_ALREADY_PENDING);
        }

        String lockKey = "question:" + sessionId;
        if (!aiLocks.add(lockKey)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        try {
            List<MockMessage> messages = messageRepository
                    .findByMockSessionIdOrderBySortOrderAscIdAsc(sessionId);
            AiPrompt prompt = contextBuilder.buildQuestion(answeredPairs(messages));
            String result = aiInvocationService.invoke(prompt);
            return MockApiMapper.toMessage(completionService.saveQuestion(sessionId, result));
        }
        finally {
            aiLocks.remove(lockKey);
        }
    }

    @Transactional
    public EndMockSessionResponse end(long sessionId) {
        MockSession session = requireSession(sessionId);
        if (session.isEnded()) {
            throw new BusinessException(ErrorCode.MOCK_SESSION_ENDED);
        }
        int answeredCount = (int) messageRepository
                .countByMockSessionIdAndMessageType(sessionId, MockMessage.TYPE_ANSWER);
        if (answeredCount > 0 && !aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }

        Instant now = Instant.now(clock);
        session.end(now);
        sessionRepository.save(session);

        if (answeredCount == 0) {
            feedbackRepository.save(MockFeedback.create(sessionId, ZERO_ANSWER_FEEDBACK, now));
            reportRepository.save(MockReport.create(sessionId, ZERO_ANSWER_REPORT, now));
            return new EndMockSessionResponse(
                    MockApiMapper.toSummary(session, 0, GENERATED_GENERATED, GENERATED_GENERATED),
                    null, EndMockSessionResponse.NOTICE_ZERO_ANSWER);
        }

        AiTask task = aiTaskService.createMockTask(AiTask.TYPE_MOCK_FEEDBACK, sessionId);
        return new EndMockSessionResponse(buildSummary(session, answeredCount), task.getId(),
                null);
    }

    @Transactional
    public MockTextResponse updateFeedback(long sessionId, String content) {
        requireSession(sessionId);
        if (aiTaskService.hasActiveMockTask(sessionId, AiTask.TYPE_MOCK_FEEDBACK)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        MockFeedback feedback = feedbackRepository.findByMockSessionId(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MOCK_FEEDBACK_NOT_FOUND));
        String normalized = requireText(content, MAX_TEXT_LENGTH, "点评内容不能为空",
                "点评内容长度不能超过 " + MAX_TEXT_LENGTH + " 个字符");
        feedback.updateContent(normalized);
        return MockApiMapper.toFeedback(feedbackRepository.save(feedback));
    }

    @Transactional
    public MockTextResponse updateReport(long sessionId, String content) {
        requireSession(sessionId);
        if (aiTaskService.hasActiveMockTask(sessionId, AiTask.TYPE_MOCK_REPORT)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        MockReport report = reportRepository.findByMockSessionId(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MOCK_REPORT_NOT_FOUND));
        String normalized = requireText(content, MAX_TEXT_LENGTH, "报告内容不能为空",
                "报告内容长度不能超过 " + MAX_TEXT_LENGTH + " 个字符");
        report.updateContent(normalized);
        return MockApiMapper.toReport(reportRepository.save(report));
    }

    public List<MockMessageResponse> translate(long sessionId) {
        requireSession(sessionId);
        List<MockMessage> answers = messageRepository
                .findByMockSessionIdAndMessageTypeOrderBySortOrderAscIdAsc(sessionId,
                        MockMessage.TYPE_ANSWER);
        if (answers.isEmpty()) {
            throw new BusinessException(ErrorCode.MOCK_ANSWER_REQUIRED);
        }
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        if (aiTaskService.hasAnyActiveMockTask(sessionId)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }

        String lockKey = "translate:" + sessionId;
        if (!aiLocks.add(lockKey)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        try {
            AiPrompt prompt = contextBuilder.buildTranslation(
                    answers.stream().map(MockMessage::getContent).toList());
            String result = aiInvocationService.invoke(prompt);
            List<String> translations = MockTranslationTextParser.parse(result, answers.size());
            List<MockMessage> updated = completionService.applyTranslations(sessionId,
                    answers.stream().map(MockMessage::getId).toList(), translations);
            return updated.stream().map(MockApiMapper::toMessage).toList();
        }
        finally {
            aiLocks.remove(lockKey);
        }
    }

    @Transactional
    public MockMessageResponse updateMessageTranslation(long sessionId, long messageId,
            String translatedText) {
        MockSession session = requireSession(sessionId);
        MockMessage message = messageRepository.findByIdAndMockSessionId(messageId, sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (!message.isAnswer()) {
            throw new BusinessException(ErrorCode.NOT_ANSWER_MESSAGE);
        }
        String normalized = requireText(translatedText, MAX_ANSWER_LENGTH,
                "日语翻译不能为空",
                "日语翻译长度不能超过 " + MAX_ANSWER_LENGTH + " 个字符");
        message.updateTranslation(normalized);
        MockMessage saved = messageRepository.save(message);
        session.touch(Instant.now(clock));
        sessionRepository.save(session);
        return MockApiMapper.toMessage(saved);
    }

    private MockSessionSummaryResponse buildSummary(MockSession session, int answeredCount) {
        boolean hasFeedback = feedbackRepository.existsByMockSessionId(session.getId());
        boolean hasReport = reportRepository.existsByMockSessionId(session.getId());
        AiTask feedbackTask = aiTaskService
                .findLatestMockTask(session.getId(), AiTask.TYPE_MOCK_FEEDBACK).orElse(null);
        AiTask reportTask = aiTaskService
                .findLatestMockTask(session.getId(), AiTask.TYPE_MOCK_REPORT).orElse(null);
        return MockApiMapper.toSummary(session, answeredCount,
                generationStatus(hasFeedback, feedbackTask),
                generationStatus(hasReport, reportTask));
    }

    private Map<Long, Integer> answerCounts(List<Long> sessionIds) {
        Map<Long, Integer> counts = new HashMap<>();
        if (sessionIds.isEmpty()) {
            return counts;
        }
        for (MockMessageJpaRepository.SessionAnswerCount row : messageRepository
                .countAnswersBySessionIds(sessionIds)) {
            counts.put(row.getSessionId(), row.getTotal().intValue());
        }
        return counts;
    }

    private List<MockQa> answeredPairs(List<MockMessage> messages) {
        List<MockQa> pairs = new ArrayList<>();
        int index = 0;
        while (index + 1 < messages.size()) {
            MockMessage question = messages.get(index);
            MockMessage answer = messages.get(index + 1);
            if (question.isQuestion() && answer.isAnswer()) {
                pairs.add(new MockQa(question.getContent(), answer.getContent()));
                index += 2;
            }
            else {
                index++;
            }
        }
        return pairs;
    }

    private MockSession requireSession(long sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private void requireInProgress(MockSession session) {
        if (session.isEnded()) {
            throw new BusinessException(ErrorCode.MOCK_SESSION_ENDED);
        }
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        if (!MockSession.STATUS_IN_PROGRESS.equals(status) && !MockSession.STATUS_ENDED.equals(status)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "模拟面试状态参数不正确");
        }
        return status;
    }

    private String generationStatus(boolean hasContent, AiTask task) {
        if (hasContent) {
            return GENERATED_GENERATED;
        }
        if (task == null) {
            return GENERATED_NOT_STARTED;
        }
        return switch (task.getStatus()) {
            case AiTask.STATUS_PENDING, AiTask.STATUS_RUNNING -> GENERATED_GENERATING;
            case AiTask.STATUS_FAILED, AiTask.STATUS_INTERRUPTED -> GENERATED_FAILED;
            default -> GENERATED_FAILED;
        };
    }

    private String requireText(String value, int maxLength, String emptyMessage,
            String tooLongMessage) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, emptyMessage);
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, tooLongMessage);
        }
        return trimmed;
    }
}
