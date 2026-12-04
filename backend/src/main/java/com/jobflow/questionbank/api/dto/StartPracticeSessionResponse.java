package com.jobflow.questionbank.api.dto;

import java.util.List;

/**
 * 开始练习结果；题库为空时不创建会话，sessionId 为 null。
 */
public record StartPracticeSessionResponse(Long sessionId, List<PracticeQuestionResponse> questions) {
}
