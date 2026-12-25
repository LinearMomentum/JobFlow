package com.jobflow.project.domain;

import java.time.LocalDate;

/**
 * 项目列表查询行：项目 ID 与最近一次尚未到来的面试日期。
 */
public record ProjectListRow(Long id, LocalDate nextInterviewDate, String nextInterviewTime) {
}
