package com.jobflow.ai.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "ai_task")
@EntityListeners(AuditingEntityListener.class)
public class AiTask {

    public static final String TYPE_SELF_INTRO_INITIAL = "self_intro_initial";
    public static final String TYPE_MOCK_FEEDBACK = "mock_feedback";
    public static final String TYPE_MOCK_REPORT = "mock_report";

    public static final String TARGET_PROJECT = "project";
    public static final String TARGET_MOCK_SESSION = "mock_session";

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_RUNNING = "running";
    public static final String STATUS_SUCCEEDED = "succeeded";
    public static final String STATUS_FAILED = "failed";
    public static final String STATUS_INTERRUPTED = "interrupted";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_type", nullable = false, length = 32)
    private String taskType;

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "target_type", nullable = false, length = 24)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "error_message")
    private String errorMessage;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected AiTask() {
    }

    public static AiTask createProjectTask(String taskType, long projectId) {
        AiTask task = new AiTask();
        task.taskType = taskType;
        task.projectId = projectId;
        task.targetType = TARGET_PROJECT;
        task.targetId = projectId;
        task.status = STATUS_PENDING;
        return task;
    }

    public static AiTask createMockTask(String taskType, long mockSessionId) {
        AiTask task = new AiTask();
        task.taskType = taskType;
        task.projectId = null;
        task.targetType = TARGET_MOCK_SESSION;
        task.targetId = mockSessionId;
        task.status = STATUS_PENDING;
        return task;
    }

    public boolean isActive() {
        return STATUS_PENDING.equals(status) || STATUS_RUNNING.equals(status);
    }

    public void markRunning(Instant now) {
        this.status = STATUS_RUNNING;
        this.startedAt = now;
    }

    public void markSucceeded(Instant now) {
        this.status = STATUS_SUCCEEDED;
        this.finishedAt = now;
        if (this.startedAt == null) {
            this.startedAt = now;
        }
    }

    public void markFailed(String errorCode, String errorMessage, Instant now) {
        this.status = STATUS_FAILED;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.finishedAt = now;
        if (this.startedAt == null) {
            this.startedAt = now;
        }
    }

    public void markInterrupted(Instant now) {
        this.status = STATUS_INTERRUPTED;
        this.finishedAt = now;
        if (this.startedAt == null) {
            this.startedAt = now;
        }
    }

    public Long getId() {
        return id;
    }

    public String getTaskType() {
        return taskType;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getTargetType() {
        return targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public String getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }
}
