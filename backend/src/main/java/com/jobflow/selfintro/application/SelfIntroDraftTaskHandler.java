package com.jobflow.selfintro.application;

import com.jobflow.ai.application.AiInvocationService;
import com.jobflow.ai.application.AiTaskService;
import com.jobflow.ai.context.SelfIntroContextBuilder;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.ai.domain.AiTaskHandler;
import com.jobflow.ai.provider.AiPrompt;
import org.springframework.stereotype.Component;

@Component
public class SelfIntroDraftTaskHandler implements AiTaskHandler {

    private final AiTaskService aiTaskService;
    private final SelfIntroContextBuilder contextBuilder;
    private final AiInvocationService aiInvocationService;
    private final SelfIntroDraftCompletionService completionService;

    public SelfIntroDraftTaskHandler(AiTaskService aiTaskService,
            SelfIntroContextBuilder contextBuilder, AiInvocationService aiInvocationService,
            SelfIntroDraftCompletionService completionService) {
        this.aiTaskService = aiTaskService;
        this.contextBuilder = contextBuilder;
        this.aiInvocationService = aiInvocationService;
        this.completionService = completionService;
    }

    @Override
    public String taskType() {
        return AiTask.TYPE_SELF_INTRO_INITIAL;
    }

    @Override
    public void execute(long taskId) {
        AiTask task = aiTaskService.getTask(taskId);
        if (!AiTask.STATUS_RUNNING.equals(task.getStatus()) || task.getProjectId() == null) {
            return;
        }
        long projectId = task.getProjectId();
        try {
            AiPrompt prompt = contextBuilder.buildInitial(projectId);
            String result = aiInvocationService.invoke(prompt);
            completionService.complete(taskId, projectId, AiTask.TYPE_SELF_INTRO_INITIAL,
                    prompt.userPrompt(), result);
        }
        catch (RuntimeException ex) {
            completionService.markFailed(projectId);
            throw ex;
        }
    }
}
