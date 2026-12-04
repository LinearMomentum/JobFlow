package com.jobflow.interview.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QaItemRequest(
        @NotBlank(message = "面试官问题不能为空")
        @Size(max = 20000, message = "问题长度不能超过 20000 个字符")
        String questionText,

        @NotBlank(message = "回答不能为空")
        @Size(max = 20000, message = "回答长度不能超过 20000 个字符")
        String answerText,

        @Min(value = 0, message = "排序号不能为负数")
        Integer sortOrder) {
}
