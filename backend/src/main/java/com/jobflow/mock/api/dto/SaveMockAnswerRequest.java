package com.jobflow.mock.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveMockAnswerRequest(
        @NotBlank(message = "回答不能为空")
        @Size(max = 20000, message = "回答长度不能超过 20000 个字符")
        String answerText) {
}
