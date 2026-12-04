package com.jobflow.ai.application.event;

public record AiTaskScheduledEvent(long taskId, String taskType, long projectId) {
}
