package com.jobflow.reverse.api.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SaveReverseQuestionsRequest(
        @NotNull(message = "items 不能为空")
        @Size(max = 100, message = "逆质问条目最多 100 条")
        List<@Valid Item> items) {

    public record Item(
            @NotBlank(message = "逆质问内容不能为空")
            @Size(max = 20000, message = "逆质问内容长度不能超过 20000 个字符")
            String content,

            @Size(max = 20000, message = "备注长度不能超过 20000 个字符")
            String note,

            @Min(value = 0, message = "排序号不能为负数")
            Integer sortOrder) {
    }
}
