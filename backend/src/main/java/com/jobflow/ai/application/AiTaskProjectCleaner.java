package com.jobflow.ai.application;

import com.jobflow.common.query.ProjectScopedDataCleaner;
import org.springframework.stereotype.Component;

@Component
public class AiTaskProjectCleaner implements ProjectScopedDataCleaner {

    private final AiTaskLifecycle lifecycle;

    public AiTaskProjectCleaner(AiTaskLifecycle lifecycle) {
        this.lifecycle = lifecycle;
    }

    @Override
    public void deleteByProjectId(long projectId) {
        lifecycle.interruptProjectTasks(projectId);
    }
}
