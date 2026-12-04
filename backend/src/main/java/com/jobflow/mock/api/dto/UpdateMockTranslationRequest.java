package com.jobflow.mock.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateMockTranslationRequest(
        @NotBlank(message = "日语翻译不能为空")
        @Size(max = 20000, message = "日语翻译长度不能超过 20000 个字符")
        String translatedText) {
}
