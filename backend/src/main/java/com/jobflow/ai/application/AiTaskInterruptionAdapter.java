package com.jobflow.ai.application;

import com.jobflow.common.query.AiTaskInterruptionPort;
import org.springframework.stereotype.Component;

@Component
public class AiTaskInterruptionAdapter implements AiTaskInterruptionPort {

    private final AiTaskLifecycle lifecycle;

    public AiTaskInterruptionAdapter(AiTaskLifecycle lifecycle) {
        this.lifecycle = lifecycle;
    }

    @Override
    public void interruptActiveTasks(long projectId, String taskType) {
        lifecycle.interruptActiveTasks(projectId, taskType);
    }
}
