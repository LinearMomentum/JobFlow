package com.jobflow.ai.application;

import java.util.List;

import com.jobflow.ai.domain.AiTask;
import com.jobflow.ai.infrastructure.AiTaskJpaRepository;
import com.jobflow.common.query.ActiveAiTaskQuery;
import org.springframework.stereotype.Component;

@Component
public class ActiveAiTaskAdapter implements ActiveAiTaskQuery {

    private static final List<String> ACTIVE_STATUSES =
            List.of(AiTask.STATUS_PENDING, AiTask.STATUS_RUNNING);

    private final AiTaskJpaRepository taskRepository;

    public ActiveAiTaskAdapter(AiTaskJpaRepository taskRepository) {
        this.taskRepository = taskRepository;
    }

    @Override
    public boolean hasActiveTask(long projectId, String taskType) {
        return taskRepository.existsByProjectIdAndTaskTypeAndStatusIn(
                projectId, taskType, ACTIVE_STATUSES);
    }
}
