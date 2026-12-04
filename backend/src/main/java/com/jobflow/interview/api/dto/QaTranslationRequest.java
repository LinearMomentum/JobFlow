package com.jobflow.interview.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QaTranslationRequest(
        @NotBlank(message = "日语问题不能为空")
        @Size(max = 20000, message = "日语问题长度不能超过 20000 个字符")
        String jpQuestionText,

        @NotBlank(message = "日语回答不能为空")
        @Size(max = 20000, message = "日语回答长度不能超过 20000 个字符")
        String jpAnswerText) {
}
