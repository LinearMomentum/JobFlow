package com.jobflow.common.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "请求参数校验失败"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "资源不存在"),
    PROJECT_NOT_FOUND(HttpStatus.NOT_FOUND, "项目不存在"),
    ROUND_NOT_FOUND(HttpStatus.NOT_FOUND, "轮次不存在"),
    QA_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "问答不存在"),
    REVIEW_NOT_FOUND(HttpStatus.NOT_FOUND, "复盘不存在"),
    ATTACHMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "附件不存在"),
    QUESTION_NOT_FOUND(HttpStatus.NOT_FOUND, "题目不存在"),
    WRONG_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "错题不存在"),
    PRACTICE_SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "练习会话不存在"),
    PRACTICE_SESSION_ENDED(HttpStatus.CONFLICT, "练习会话已结束"),
    PRACTICE_QUESTION_MISMATCH(HttpStatus.BAD_REQUEST, "题目不属于当前练习范围"),
    QUALIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "资格记录不存在"),
    AI_TASK_NOT_FOUND(HttpStatus.NOT_FOUND, "AI 任务不存在"),
    TARGET_NOT_FOUND(HttpStatus.CONFLICT, "任务目标不存在"),
    ROUND_LIMIT_REACHED(HttpStatus.CONFLICT, "项目已有 3 轮"),
    AI_NOT_CONFIGURED(HttpStatus.CONFLICT, "AI 未配置或未启用"),
    AI_TASK_ALREADY_RUNNING(HttpStatus.CONFLICT, "同场景同目标已有活动任务"),
    AI_TASK_NOT_RETRYABLE(HttpStatus.CONFLICT, "任务状态不可重试"),
    PENDING_OVERWRITE_CONFIRMATION_REQUIRED(HttpStatus.CONFLICT, "已有待采纳版本，需要确认覆盖"),
    SELF_INTRO_PENDING_NOT_FOUND(HttpStatus.CONFLICT, "无待采纳版本"),
    SELF_INTRO_FINAL_REQUIRED(HttpStatus.CONFLICT, "改写前没有最终版"),
    SELF_INTRO_FINAL_EXISTS(HttpStatus.CONFLICT, "已有最终版"),
    REVERSE_PREREQUISITE_MISSING(HttpStatus.CONFLICT, "缺少逆质问所需岗位或案件信息"),
    REVERSE_ACTION_NOT_APPLICABLE(HttpStatus.CONFLICT, "当前轮次不适用该逆质问操作"),
    PREVIOUS_REVIEW_REQUIRED(HttpStatus.CONFLICT, "缺少上一轮复盘"),
    QA_REQUIRED(HttpStatus.CONFLICT, "没有问答记录"),
    TRANSLATION_NOT_FOUND(HttpStatus.CONFLICT, "翻译不存在"),
    MOCK_REVIEWS_REQUIRED(HttpStatus.CONFLICT, "没有已保存复盘，不能开始模拟面试"),
    MOCK_SESSION_ENDED(HttpStatus.CONFLICT, "模拟面试已结束"),
    MOCK_ANSWER_REQUIRED(HttpStatus.CONFLICT, "没有已回答题目"),
    MOCK_ANSWER_OUT_OF_ORDER(HttpStatus.CONFLICT, "当前没有待回答的问题"),
    MOCK_QUESTION_ALREADY_PENDING(HttpStatus.CONFLICT, "上一题尚未回答"),
    MOCK_FEEDBACK_NOT_FOUND(HttpStatus.NOT_FOUND, "点评不存在"),
    MOCK_REPORT_NOT_FOUND(HttpStatus.NOT_FOUND, "报告不存在"),
    NOT_ANSWER_MESSAGE(HttpStatus.CONFLICT, "仅回答消息可保存翻译"),
    CATEGORY_REQUIRED(HttpStatus.BAD_REQUEST, "按知识点练习但未提供分类"),
    IMPORT_FILE_INVALID(HttpStatus.BAD_REQUEST, "导入文件格式不正确"),
    AI_CONFIG_INVALID(HttpStatus.BAD_REQUEST, "AI 配置字段不完整或冲突"),
    UNSUPPORTED_FILE_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "不支持的文件类型"),
    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "文件过大"),
    AI_PROVIDER_ERROR(HttpStatus.BAD_GATEWAY, "外部 AI 调用失败"),
    AI_PROVIDER_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "外部 AI 调用超时"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "请求方法不支持"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "服务端内部错误");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
