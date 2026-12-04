package com.jobflow.questionbank.application;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.jobflow.ai.application.AiInvocationService;
import com.jobflow.ai.context.QuestionExplanationContextBuilder;
import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.AiAvailabilityQuery;
import com.jobflow.questionbank.api.QuestionBankApiMapper;
import com.jobflow.questionbank.api.dto.QuestionBankSummaryItemResponse;
import com.jobflow.questionbank.api.dto.QuestionBankSummaryResponse;
import com.jobflow.questionbank.api.dto.QuestionCategoryItemResponse;
import com.jobflow.questionbank.api.dto.QuestionCategoryListResponse;
import com.jobflow.questionbank.api.dto.QuestionDetailResponse;
import com.jobflow.questionbank.domain.ExamCode;
import com.jobflow.questionbank.domain.Question;
import com.jobflow.questionbank.domain.QuestionPassage;
import com.jobflow.questionbank.infrastructure.QuestionJpaRepository;
import com.jobflow.questionbank.infrastructure.QuestionPassageJpaRepository;
import com.jobflow.questionbank.infrastructure.WrongItemJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * M7 题库：统计、知识点、题目详情与 AI 解析；练习出题/判题由 PracticeSessionService 负责。
 */
@Service
public class QuestionBankService {

    private final QuestionJpaRepository questionRepository;
    private final QuestionPassageJpaRepository passageRepository;
    private final WrongItemJpaRepository wrongItemRepository;
    private final AiAvailabilityQuery aiAvailabilityQuery;
    private final AiInvocationService aiInvocationService;
    private final QuestionExplanationContextBuilder contextBuilder;
    private final QuestionAiCompletionService completionService;
    private final Set<Long> explanationLocks = ConcurrentHashMap.newKeySet();

    public QuestionBankService(QuestionJpaRepository questionRepository,
            QuestionPassageJpaRepository passageRepository,
            WrongItemJpaRepository wrongItemRepository,
            AiAvailabilityQuery aiAvailabilityQuery, AiInvocationService aiInvocationService,
            QuestionExplanationContextBuilder contextBuilder,
            QuestionAiCompletionService completionService) {
        this.questionRepository = questionRepository;
        this.passageRepository = passageRepository;
        this.wrongItemRepository = wrongItemRepository;
        this.aiAvailabilityQuery = aiAvailabilityQuery;
        this.aiInvocationService = aiInvocationService;
        this.contextBuilder = contextBuilder;
        this.completionService = completionService;
    }

    @Transactional(readOnly = true)
    public QuestionBankSummaryResponse summary() {
        Map<String, Long> questionCounts = new HashMap<>();
        for (QuestionJpaRepository.ExamCount row : questionRepository.countByExamCode()) {
            questionCounts.put(row.getExamCode(), row.getTotal());
        }
        Map<String, Long> wrongCounts = new HashMap<>();
        for (WrongItemJpaRepository.ExamCount row : wrongItemRepository.countByExamCode()) {
            wrongCounts.put(row.getExamCode(), row.getTotal());
        }
        List<QuestionBankSummaryItemResponse> items = ExamCode.ALL.stream()
                .map(examCode -> new QuestionBankSummaryItemResponse(examCode,
                        questionCounts.getOrDefault(examCode, 0L),
                        wrongCounts.getOrDefault(examCode, 0L)))
                .toList();
        return new QuestionBankSummaryResponse(items);
    }

    @Transactional(readOnly = true)
    public QuestionCategoryListResponse categories(String examCode) {
        requireExamCode(examCode);
        List<QuestionCategoryItemResponse> items = questionRepository
                .findCategories(examCode).stream()
                .map(row -> new QuestionCategoryItemResponse(row.getCategory(), row.getTotal()))
                .toList();
        return new QuestionCategoryListResponse(items);
    }

    @Transactional(readOnly = true)
    public QuestionDetailResponse getQuestion(long questionId) {
        Question question = requireQuestion(questionId);
        return QuestionBankApiMapper.toDetail(question, findPassage(question));
    }

    public QuestionDetailResponse generateAiExplanation(long questionId) {
        Question question = requireQuestion(questionId);
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        if (!explanationLocks.add(questionId)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        try {
            QuestionPassage passage = findPassage(question);
            AiPrompt prompt = contextBuilder.build(question, passage);
            String result = aiInvocationService.invoke(prompt);
            return QuestionBankApiMapper.toDetail(
                    completionService.applyAiExplanation(questionId, result), passage);
        }
        finally {
            explanationLocks.remove(questionId);
        }
    }

    private Question requireQuestion(long questionId) {
        return questionRepository.findById(questionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.QUESTION_NOT_FOUND));
    }

    private QuestionPassage findPassage(Question question) {
        if (question.getPassageId() == null) {
            return null;
        }
        return passageRepository.findById(question.getPassageId()).orElse(null);
    }

    private void requireExamCode(String examCode) {
        if (!ExamCode.isValid(examCode)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "examCode 必须为 ap / fe / toeic / spi / jlpt_n1");
        }
    }
}
