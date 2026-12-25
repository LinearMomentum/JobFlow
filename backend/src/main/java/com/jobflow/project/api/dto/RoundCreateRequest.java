package com.jobflow.project.api.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RoundCreateRequest(
        @Size(max = 50, message = "轮次名称长度不能超过 50 个字符")
        String name,

        @NotNull(message = "面试日期不能为空")
        LocalDate interviewDate,
        String interviewTime,
        String interviewUrl,

        @NotNull(message = "计划时长不能为空")
        @Min(value = 1, message = "计划时长必须为 1–1440 分钟")
        @Max(value = 1440, message = "计划时长必须为 1–1440 分钟")
        Integer plannedDurationMinutes) {
}
