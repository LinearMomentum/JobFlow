package com.jobflow.questionbank.application;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.questionbank.domain.Question;
import com.jobflow.questionbank.infrastructure.QuestionJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 题库 AI 解析落库；不写项目 AI 生成记录。
 */
@Service
public class QuestionAiCompletionService {

    private static final int MAX_EXPLANATION_LENGTH = 100_000;

    private final QuestionJpaRepository questionRepository;

    public QuestionAiCompletionService(QuestionJpaRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    @Transactional
    public Question applyAiExplanation(long questionId, String result) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.QUESTION_NOT_FOUND));
        if (result == null || result.isBlank()) {
            throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 返回内容为空");
        }
        String trimmed = result.trim();
        if (trimmed.length() > MAX_EXPLANATION_LENGTH) {
            throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 返回内容过长");
        }
        question.updateAiExplanation(trimmed);
        return questionRepository.save(question);
    }
}
