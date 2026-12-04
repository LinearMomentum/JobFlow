package com.jobflow.ai.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AiConfigUpdateRequest(
        @Size(max = 500, message = "endpoint 长度不能超过 500 个字符")
        String endpoint,

        @Size(max = 4096, message = "API Key 长度不能超过 4096 个字符")
        String apiKey,

        @Size(max = 100, message = "模型名称长度不能超过 100 个字符")
        String model,

        @NotNull(message = "enabled 不能为空")
        Boolean enabled,

        Boolean clearApiKey) {
}
