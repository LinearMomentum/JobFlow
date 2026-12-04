package com.jobflow.ai.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

import com.jobflow.ai.application.event.AiTaskFailedEvent;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.ai.infrastructure.AiTaskJpaRepository;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiTaskLifecycle {

    private static final Collection<String> ACTIVE_STATUSES =
            List.of(AiTask.STATUS_PENDING, AiTask.STATUS_RUNNING);

    private final AiTaskJpaRepository taskRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public AiTaskLifecycle(AiTaskJpaRepository taskRepository,
            ApplicationEventPublisher eventPublisher, Clock clock) {
        this.taskRepository = taskRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AiTask markRunning(long taskId) {
        AiTask task = taskRepository.findById(taskId).orElse(null);
        if (task == null || !AiTask.STATUS_PENDING.equals(task.getStatus())) {
            return null;
        }
        task.markRunning(Instant.now(clock));
        return taskRepository.save(task);
    }

    /**
     * 在业务结果保存事务内调用，保证结果与任务成功状态一起提交。
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public void markSucceeded(long taskId) {
        AiTask task = taskRepository.findById(taskId).orElse(null);
        if (task == null || !AiTask.STATUS_RUNNING.equals(task.getStatus())) {
            return;
        }
        task.markSucceeded(Instant.now(clock));
        taskRepository.save(task);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(long taskId, RuntimeException error) {
        fail(taskId, errorCode(error), safeMessage(error));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(long taskId, ErrorCode errorCode, String message) {
        fail(taskId, errorCode.name(), message);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(long taskId, String errorCode, String message) {
        AiTask task = taskRepository.findById(taskId).orElse(null);
        if (task == null || !task.isActive()) {
            return;
        }
        task.markFailed(errorCode, truncate(message, 2000), Instant.now(clock));
        taskRepository.save(task);
        if (task.getProjectId() != null) {
            eventPublisher.publishEvent(
                    new AiTaskFailedEvent(taskId, task.getTaskType(), task.getProjectId()));
        }
    }

    @Transactional
    public void interruptActiveTasks(long projectId, String taskType) {
        List<AiTask> tasks = taskRepository.findByProjectIdAndTaskTypeAndStatusIn(
                projectId, taskType, ACTIVE_STATUSES);
        Instant now = Instant.now(clock);
        for (AiTask task : tasks) {
            task.markInterrupted(now);
        }
        taskRepository.saveAll(tasks);
    }

    @Transactional
    public void interruptProjectTasks(long projectId) {
        List<AiTask> tasks = taskRepository.findByProjectIdAndStatusIn(projectId, ACTIVE_STATUSES);
        Instant now = Instant.now(clock);
        for (AiTask task : tasks) {
            task.markInterrupted(now);
        }
        taskRepository.saveAll(tasks);
    }

    @Transactional
    public int interruptOrphanedTasks() {
        List<AiTask> tasks = taskRepository.findByStatusIn(ACTIVE_STATUSES);
        Instant now = Instant.now(clock);
        for (AiTask task : tasks) {
            task.markInterrupted(now);
        }
        taskRepository.saveAll(tasks);
        for (AiTask task : tasks) {
            if (task.getProjectId() != null) {
                eventPublisher.publishEvent(new AiTaskFailedEvent(
                        task.getId(), task.getTaskType(), task.getProjectId()));
            }
        }
        return tasks.size();
    }

    private String errorCode(RuntimeException error) {
        if (error instanceof BusinessException businessException) {
            return businessException.errorCode().name();
        }
        return ErrorCode.INTERNAL_ERROR.name();
    }

    private String safeMessage(RuntimeException error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? "AI 任务执行失败" : message;
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
