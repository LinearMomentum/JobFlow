package com.jobflow.selfintro.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveContentRequest(
        @NotBlank(message = "内容不能为空")
        @Size(max = 100000, message = "内容长度不能超过 100000 个字符")
        String content) {
}
