package com.jobflow.questionbank.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record SubmitPracticeAnswerRequest(
        @NotNull(message = "questionId 不能为空")
        Long questionId,

        @NotBlank(message = "答案不能为空")
        @Pattern(regexp = "[A-Ja-j]", message = "答案必须为 A〜J")
        String selectedAnswer) {
}
