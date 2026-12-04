package com.jobflow.ai.application;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.jobflow.ai.domain.AiTask;
import com.jobflow.ai.domain.AiTaskHandler;
import com.jobflow.common.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class AiTaskExecutor {

    private static final Logger log = LoggerFactory.getLogger(AiTaskExecutor.class);

    private final AiTaskLifecycle lifecycle;
    private final Map<String, AiTaskHandler> handlers;

    public AiTaskExecutor(AiTaskLifecycle lifecycle, List<AiTaskHandler> handlers) {
        this.lifecycle = lifecycle;
        this.handlers = handlers.stream()
                .collect(Collectors.toUnmodifiableMap(AiTaskHandler::taskType, Function.identity()));
    }

    @Async("taskExecutor")
    public void run(long taskId) {
        AiTask task = lifecycle.markRunning(taskId);
        if (task == null) {
            return;
        }
        AiTaskHandler handler = handlers.get(task.getTaskType());
        if (handler == null) {
            lifecycle.fail(taskId, ErrorCode.INTERNAL_ERROR, "未找到 AI 任务处理器");
            return;
        }
        try {
            handler.execute(taskId);
        }
        catch (RuntimeException ex) {
            log.warn("AI task {} failed: {}", taskId, ex.getMessage());
            lifecycle.fail(taskId, ex);
        }
    }
}
