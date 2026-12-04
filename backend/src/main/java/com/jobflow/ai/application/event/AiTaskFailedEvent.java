package com.jobflow.ai.application.event;

public record AiTaskFailedEvent(long taskId, String taskType, long projectId) {
}
