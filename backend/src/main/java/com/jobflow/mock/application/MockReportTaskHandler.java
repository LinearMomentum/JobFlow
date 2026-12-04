package com.jobflow.mock.application;

import com.jobflow.ai.application.AiInvocationService;
import com.jobflow.ai.application.AiTaskService;
import com.jobflow.ai.context.MockInterviewContextBuilder;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.ai.domain.AiTaskHandler;
import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.mock.domain.MockFeedback;
import com.jobflow.mock.infrastructure.MockFeedbackJpaRepository;
import com.jobflow.mock.infrastructure.MockSessionJpaRepository;
import org.springframework.stereotype.Component;

@Component
public class MockReportTaskHandler implements AiTaskHandler {

    private final AiTaskService aiTaskService;
    private final MockSessionJpaRepository sessionRepository;
    private final MockFeedbackJpaRepository feedbackRepository;
    private final MockConversationSupport conversationSupport;
    private final MockInterviewContextBuilder contextBuilder;
    private final AiInvocationService aiInvocationService;
    private final MockAiCompletionService completionService;

    public MockReportTaskHandler(AiTaskService aiTaskService,
            MockSessionJpaRepository sessionRepository,
            MockFeedbackJpaRepository feedbackRepository,
            MockConversationSupport conversationSupport,
            MockInterviewContextBuilder contextBuilder, AiInvocationService aiInvocationService,
            MockAiCompletionService completionService) {
        this.aiTaskService = aiTaskService;
        this.sessionRepository = sessionRepository;
        this.feedbackRepository = feedbackRepository;
        this.conversationSupport = conversationSupport;
        this.contextBuilder = contextBuilder;
        this.aiInvocationService = aiInvocationService;
        this.completionService = completionService;
    }

    @Override
    public String taskType() {
        return AiTask.TYPE_MOCK_REPORT;
    }

    @Override
    public void execute(long taskId) {
        AiTask task = aiTaskService.getTask(taskId);
        if (!AiTask.STATUS_RUNNING.equals(task.getStatus())
                || !AiTask.TARGET_MOCK_SESSION.equals(task.getTargetType())) {
            return;
        }
        long sessionId = task.getTargetId();
        if (!sessionRepository.existsById(sessionId)) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        MockFeedback feedback = feedbackRepository.findByMockSessionId(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MOCK_FEEDBACK_NOT_FOUND));
        AiPrompt prompt = contextBuilder.buildReport(
                conversationSupport.answeredPairs(sessionId), feedback.getContent());
        String result = aiInvocationService.invoke(prompt);
        completionService.completeReport(taskId, sessionId, result);
    }
}
