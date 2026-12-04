package com.jobflow.ai.api;

import com.jobflow.ai.api.dto.AiConfigResponse;
import com.jobflow.ai.api.dto.AiTaskResponse;
import com.jobflow.ai.api.dto.ConnectionTestResponse;
import com.jobflow.ai.application.AiConfigService;
import com.jobflow.ai.domain.AiTask;

public final class AiApiMapper {

    private AiApiMapper() {
    }

    public static AiConfigResponse toConfig(AiConfigService.AiConfigResponseData data) {
        return new AiConfigResponse(data.configured(), data.endpoint(), data.model(),
                data.enabled(), data.hasApiKey(), data.lastTestStatus(), data.lastTestedAt(),
                data.updatedAt());
    }

    public static ConnectionTestResponse toTestResult(AiConfigService.ConnectionTestData data) {
        return new ConnectionTestResponse(data.connected(), data.errorCode(), data.message(),
                data.testedAt());
    }

    public static AiTaskResponse toTask(AiTask task) {
        return new AiTaskResponse(task.getId(), task.getTaskType(), task.getTargetType(),
                task.getTargetId(), task.getProjectId(), task.getStatus(), task.getErrorCode(),
                task.getErrorMessage(), task.getCreatedAt(), task.getUpdatedAt(),
                task.getStartedAt(), task.getFinishedAt());
    }
}
