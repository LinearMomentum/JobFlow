package com.jobflow.interview.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveReviewRequest(
        @NotBlank(message = "复盘内容不能为空")
        @Size(max = 100000, message = "复盘内容长度不能超过 100000 个字符")
        String content) {
}
