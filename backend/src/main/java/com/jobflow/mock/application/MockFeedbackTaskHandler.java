package com.jobflow.mock.application;

import com.jobflow.ai.application.AiInvocationService;
import com.jobflow.ai.application.AiTaskService;
import com.jobflow.ai.context.MockInterviewContextBuilder;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.ai.domain.AiTaskHandler;
import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.mock.infrastructure.MockSessionJpaRepository;
import org.springframework.stereotype.Component;

@Component
public class MockFeedbackTaskHandler implements AiTaskHandler {

    private final AiTaskService aiTaskService;
    private final MockSessionJpaRepository sessionRepository;
    private final MockConversationSupport conversationSupport;
    private final MockInterviewContextBuilder contextBuilder;
    private final AiInvocationService aiInvocationService;
    private final MockAiCompletionService completionService;

    public MockFeedbackTaskHandler(AiTaskService aiTaskService,
            MockSessionJpaRepository sessionRepository,
            MockConversationSupport conversationSupport,
            MockInterviewContextBuilder contextBuilder, AiInvocationService aiInvocationService,
            MockAiCompletionService completionService) {
        this.aiTaskService = aiTaskService;
        this.sessionRepository = sessionRepository;
        this.conversationSupport = conversationSupport;
        this.contextBuilder = contextBuilder;
        this.aiInvocationService = aiInvocationService;
        this.completionService = completionService;
    }

    @Override
    public String taskType() {
        return AiTask.TYPE_MOCK_FEEDBACK;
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
        AiPrompt prompt = contextBuilder.buildFeedback(
                conversationSupport.answeredPairs(sessionId));
        String result = aiInvocationService.invoke(prompt);
        completionService.completeFeedback(taskId, sessionId, result);
    }
}
