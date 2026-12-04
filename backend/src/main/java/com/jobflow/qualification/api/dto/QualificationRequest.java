package com.jobflow.qualification.api.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record QualificationRequest(
        @NotBlank(message = "资格名不能为空")
        @Size(max = 100, message = "资格名长度不能超过 100 个字符")
        String name,

        @NotNull(message = "取得日不能为空")
        LocalDate acquiredDate,

        @Size(max = 64, message = "分数长度不能超过 64 个字符")
        String score) {
}
