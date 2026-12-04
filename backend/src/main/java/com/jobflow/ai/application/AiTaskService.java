package com.jobflow.ai.application;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.jobflow.ai.application.event.AiTaskScheduledEvent;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.ai.infrastructure.AiTaskJpaRepository;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.MockSessionTaskQuery;
import com.jobflow.common.query.ProjectQueryPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiTaskService {

    private static final List<String> ACTIVE_STATUSES =
            List.of(AiTask.STATUS_PENDING, AiTask.STATUS_RUNNING);

    private static final List<String> MOCK_TASK_TYPES =
            List.of(AiTask.TYPE_MOCK_FEEDBACK, AiTask.TYPE_MOCK_REPORT);

    private final AiTaskJpaRepository taskRepository;
    private final AiConfigService aiConfigService;
    private final ProjectQueryPort projectQueryPort;
    private final MockSessionTaskQuery mockSessionTaskQuery;
    private final AiTaskLifecycle lifecycle;
    private final AiTaskScheduler taskScheduler;
    private final ApplicationEventPublisher eventPublisher;

    public AiTaskService(AiTaskJpaRepository taskRepository, AiConfigService aiConfigService,
            ProjectQueryPort projectQueryPort, MockSessionTaskQuery mockSessionTaskQuery,
            AiTaskLifecycle lifecycle, AiTaskScheduler taskScheduler,
            ApplicationEventPublisher eventPublisher) {
        this.taskRepository = taskRepository;
        this.aiConfigService = aiConfigService;
        this.projectQueryPort = projectQueryPort;
        this.mockSessionTaskQuery = mockSessionTaskQuery;
        this.lifecycle = lifecycle;
        this.taskScheduler = taskScheduler;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public AiTask createProjectTask(String taskType, long projectId) {
        if (!aiConfigService.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        if (hasActiveTask(projectId, taskType)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        AiTask task = AiTask.createProjectTask(taskType, projectId);
        AiTask saved = taskRepository.save(task);
        eventPublisher.publishEvent(
                new AiTaskScheduledEvent(saved.getId(), taskType, projectId));
        taskScheduler.scheduleAfterCommit(saved.getId());
        return saved;
    }

    /**
     * 创建模拟面试点评/报告任务；不写项目 AI 记录。
     */
    @Transactional
    public AiTask createMockTask(String taskType, long mockSessionId) {
        if (!MOCK_TASK_TYPES.contains(taskType)) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "不支持的模拟面试任务类型");
        }
        if (!aiConfigService.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        if (hasActiveMockTask(mockSessionId, taskType)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        AiTask task = AiTask.createMockTask(taskType, mockSessionId);
        AiTask saved = taskRepository.save(task);
        taskScheduler.scheduleAfterCommit(saved.getId());
        return saved;
    }

    @Transactional(readOnly = true)
    public AiTask getTask(long taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AI_TASK_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public Optional<Long> findLatestTaskId(long projectId, String taskType) {
        return taskRepository.findTopByProjectIdAndTaskTypeOrderByIdDesc(projectId, taskType)
                .map(AiTask::getId);
    }

    @Transactional(readOnly = true)
    public Optional<AiTask> findLatestMockTask(long mockSessionId, String taskType) {
        return taskRepository.findTopByTargetTypeAndTargetIdAndTaskTypeOrderByIdDesc(
                AiTask.TARGET_MOCK_SESSION, mockSessionId, taskType);
    }

    @Transactional(readOnly = true)
    public Map<Long, AiTask> findLatestMockTasks(Collection<Long> mockSessionIds,
            String taskType) {
        if (mockSessionIds == null || mockSessionIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, AiTask> latest = new LinkedHashMap<>();
        List<AiTask> tasks = taskRepository.findByTargetTypeAndTargetIdInAndTaskTypeOrderByIdDesc(
                AiTask.TARGET_MOCK_SESSION, mockSessionIds, taskType);
        for (AiTask task : tasks) {
            latest.putIfAbsent(task.getTargetId(), task);
        }
        return latest;
    }

    @Transactional(readOnly = true)
    public boolean hasActiveMockTask(long mockSessionId, String taskType) {
        return taskRepository.existsByTargetTypeAndTargetIdAndTaskTypeAndStatusIn(
                AiTask.TARGET_MOCK_SESSION, mockSessionId, taskType, ACTIVE_STATUSES);
    }

    @Transactional(readOnly = true)
    public boolean hasAnyActiveMockTask(long mockSessionId) {
        return taskRepository.existsByTargetTypeAndTargetIdAndStatusIn(
                AiTask.TARGET_MOCK_SESSION, mockSessionId, ACTIVE_STATUSES);
    }

    @Transactional(readOnly = true)
    public boolean isRunning(long taskId) {
        return taskRepository.findById(taskId)
                .map(task -> AiTask.STATUS_RUNNING.equals(task.getStatus()))
                .orElse(false);
    }

    @Transactional
    public AiTask retry(long taskId) {
        AiTask original = taskRepository.findById(taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AI_TASK_NOT_FOUND));
        if (!AiTask.STATUS_FAILED.equals(original.getStatus())
                && !AiTask.STATUS_INTERRUPTED.equals(original.getStatus())) {
            throw new BusinessException(ErrorCode.AI_TASK_NOT_RETRYABLE);
        }
        if (AiTask.TYPE_SELF_INTRO_INITIAL.equals(original.getTaskType())) {
            return retryProjectTask(original);
        }
        if (MOCK_TASK_TYPES.contains(original.getTaskType())) {
            return retryMockTask(original);
        }
        throw new BusinessException(ErrorCode.TARGET_NOT_FOUND);
    }

    private AiTask retryProjectTask(AiTask original) {
        if (!AiTask.TARGET_PROJECT.equals(original.getTargetType())
                || original.getProjectId() == null
                || !projectQueryPort.exists(original.getProjectId())) {
            throw new BusinessException(ErrorCode.TARGET_NOT_FOUND);
        }
        if (!aiConfigService.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        if (hasActiveTask(original.getProjectId(), original.getTaskType())) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }

        AiTask retried = AiTask.createProjectTask(original.getTaskType(), original.getProjectId());
        AiTask saved = taskRepository.save(retried);
        eventPublisher.publishEvent(new AiTaskScheduledEvent(
                saved.getId(), saved.getTaskType(), saved.getProjectId()));
        taskScheduler.scheduleAfterCommit(saved.getId());
        return saved;
    }

    private AiTask retryMockTask(AiTask original) {
        long sessionId = original.getTargetId();
        if (!AiTask.TARGET_MOCK_SESSION.equals(original.getTargetType())
                || !mockSessionTaskQuery.exists(sessionId)
                || !mockSessionTaskQuery.isEnded(sessionId)) {
            throw new BusinessException(ErrorCode.TARGET_NOT_FOUND);
        }
        if (AiTask.TYPE_MOCK_REPORT.equals(original.getTaskType())
                && !mockSessionTaskQuery.hasFeedback(sessionId)) {
            throw new BusinessException(ErrorCode.MOCK_FEEDBACK_NOT_FOUND);
        }
        if (!aiConfigService.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        if (hasActiveMockTask(sessionId, original.getTaskType())) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        AiTask retried = AiTask.createMockTask(original.getTaskType(), sessionId);
        AiTask saved = taskRepository.save(retried);
        taskScheduler.scheduleAfterCommit(saved.getId());
        return saved;
    }

    public void markSucceeded(long taskId) {
        lifecycle.markSucceeded(taskId);
    }

    private boolean hasActiveTask(long projectId, String taskType) {
        return taskRepository.existsByProjectIdAndTaskTypeAndStatusIn(
                projectId, taskType, ACTIVE_STATUSES);
    }
}
