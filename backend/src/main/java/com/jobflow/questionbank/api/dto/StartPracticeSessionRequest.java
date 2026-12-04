package com.jobflow.questionbank.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record StartPracticeSessionRequest(
        @NotBlank(message = "examCode 不能为空")
        String examCode,

        @NotBlank(message = "mode 不能为空")
        String mode,

        String category,

        @Min(value = 1, message = "limit 至少为 1")
        @Max(value = 500, message = "limit 最多为 500")
        Integer limit) {
}
