package com.jobflow.project.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateProjectRequest(
        @NotBlank(message = "项目类型不能为空")
        @Pattern(regexp = "company_interview|case_interview",
                message = "项目类型必须为 company_interview 或 case_interview")
        String projectType,

        @NotBlank(message = "公司名称不能为空")
        @Size(max = 200, message = "公司名称长度不能超过 200 个字符")
        String companyName,

        @Size(max = 100, message = "应聘平台不能超过 100 个字符")
        String applicationPlatform,

        @Size(max = 100, message = "公司性质长度不能超过 100 个字符")
        String companyNature,

        @Size(max = 300, message = "公司地址长度不能超过 300 个字符")
        String companyAddress,

        @Size(max = 100000, message = "业务范围长度不能超过 100000 个字符")
        String companyScope,

        @Size(max = 200, message = "岗位名称长度不能超过 200 个字符")
        String jobTitle,

        @Size(max = 100000, message = "岗位介绍长度不能超过 100000 个字符")
        String jobDescription,

        @Size(max = 200, message = "案件名称长度不能超过 200 个字符")
        String caseTitle,

        @Size(max = 100000, message = "案件详情长度不能超过 100000 个字符")
        String caseDescription) {
}
