package com.jobflow.interview.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.jobflow.ai.application.AiInvocationService;
import com.jobflow.ai.context.InterviewReviewContextBuilder;
import com.jobflow.ai.context.QaTranslationContextBuilder;
import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.AiAvailabilityQuery;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.common.query.RoundQueryPort;
import com.jobflow.interview.api.InterviewApiMapper;
import com.jobflow.interview.api.dto.QaItemResponse;
import com.jobflow.interview.api.dto.ReviewResponse;
import com.jobflow.interview.domain.QaItem;
import com.jobflow.interview.domain.QaTranslation;
import com.jobflow.interview.domain.RoundReview;
import com.jobflow.interview.infrastructure.QaItemJpaRepository;
import com.jobflow.interview.infrastructure.QaTranslationJpaRepository;
import com.jobflow.interview.infrastructure.RoundReviewJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * M4 面试问答、复盘与日语翻译。
 */
@Service
public class InterviewService {

    private final QaItemJpaRepository qaItemRepository;
    private final QaTranslationJpaRepository translationRepository;
    private final RoundReviewJpaRepository reviewRepository;
    private final RoundQueryPort roundQueryPort;
    private final ProjectQueryPort projectQueryPort;
    private final AiAvailabilityQuery aiAvailabilityQuery;
    private final AiInvocationService aiInvocationService;
    private final QaTranslationContextBuilder translationContextBuilder;
    private final InterviewReviewContextBuilder reviewContextBuilder;
    private final InterviewAiCompletionService completionService;
    private final Set<String> aiLocks = ConcurrentHashMap.newKeySet();

    public InterviewService(QaItemJpaRepository qaItemRepository,
            QaTranslationJpaRepository translationRepository,
            RoundReviewJpaRepository reviewRepository, RoundQueryPort roundQueryPort,
            ProjectQueryPort projectQueryPort, AiAvailabilityQuery aiAvailabilityQuery,
            AiInvocationService aiInvocationService,
            QaTranslationContextBuilder translationContextBuilder,
            InterviewReviewContextBuilder reviewContextBuilder,
            InterviewAiCompletionService completionService) {
        this.qaItemRepository = qaItemRepository;
        this.translationRepository = translationRepository;
        this.reviewRepository = reviewRepository;
        this.roundQueryPort = roundQueryPort;
        this.projectQueryPort = projectQueryPort;
        this.aiAvailabilityQuery = aiAvailabilityQuery;
        this.aiInvocationService = aiInvocationService;
        this.translationContextBuilder = translationContextBuilder;
        this.reviewContextBuilder = reviewContextBuilder;
        this.completionService = completionService;
    }

    @Transactional(readOnly = true)
    public List<QaItemResponse> listQa(long projectId, long roundId) {
        requireRound(projectId, roundId);
        return listQaInternal(roundId);
    }

    @Transactional
    public QaItemResponse createQa(long projectId, long roundId, String questionText,
            String answerText, Integer sortOrder) {
        requireRound(projectId, roundId);
        int order = sortOrder == null ? nextSortOrder(roundId) : sortOrder;
        QaItem saved = qaItemRepository.save(
                QaItem.create(roundId, order, questionText.trim(), answerText.trim()));
        projectQueryPort.touch(projectId);
        return InterviewApiMapper.toQaItem(saved, null);
    }

    @Transactional
    public QaItemResponse updateQa(long projectId, long roundId, long qaItemId,
            String questionText, String answerText, Integer sortOrder) {
        requireRound(projectId, roundId);
        QaItem item = requireQaItem(roundId, qaItemId);
        int order = sortOrder == null ? item.getSortOrder() : sortOrder;
        item.update(questionText.trim(), answerText.trim(), order);
        QaItem saved = qaItemRepository.save(item);
        projectQueryPort.touch(projectId);
        QaTranslation translation = translationRepository.findByQaItemId(qaItemId).orElse(null);
        return InterviewApiMapper.toQaItem(saved, translation);
    }

    @Transactional
    public long deleteQa(long projectId, long roundId, long qaItemId) {
        requireRound(projectId, roundId);
        QaItem item = requireQaItem(roundId, qaItemId);
        translationRepository.deleteByQaItemId(qaItemId);
        qaItemRepository.delete(item);
        projectQueryPort.touch(projectId);
        return qaItemId;
    }

    @Transactional
    public QaItemResponse updateTranslation(long projectId, long roundId, long qaItemId,
            String jpQuestionText, String jpAnswerText) {
        requireRound(projectId, roundId);
        QaItem item = requireQaItem(roundId, qaItemId);
        QaTranslation translation = translationRepository.findByQaItemId(qaItemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TRANSLATION_NOT_FOUND));
        translation.update(jpQuestionText.trim(), jpAnswerText.trim());
        QaTranslation saved = translationRepository.save(translation);
        projectQueryPort.touch(projectId);
        return InterviewApiMapper.toQaItem(item, saved);
    }

    public List<QaItemResponse> translateRound(long projectId, long roundId) {
        RoundQueryPort.RoundContext round = requireRound(projectId, roundId);
        List<QaItem> items = qaItemRepository.findByRoundIdOrderBySortOrderAscIdAsc(roundId);
        if (items.isEmpty()) {
            throw new BusinessException(ErrorCode.QA_REQUIRED);
        }
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        String lockKey = "translate:" + roundId;
        if (!aiLocks.add(lockKey)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        try {
            AiPrompt prompt = translationContextBuilder.build(items);
            String result = aiInvocationService.invoke(prompt);
            List<QaTranslationTextParser.Translation> translations =
                    QaTranslationTextParser.parse(result, items.size());
            completionService.applyTranslations(round.projectId(), items, translations,
                    prompt.userPrompt(), result);
            return listQaInternal(roundId);
        }
        finally {
            aiLocks.remove(lockKey);
        }
    }

    @Transactional(readOnly = true)
    public ReviewResponse getReview(long projectId, long roundId) {
        requireRound(projectId, roundId);
        return InterviewApiMapper.toReview(reviewRepository.findByRoundId(roundId).orElse(null));
    }

    public ReviewResponse generateReview(long projectId, long roundId) {
        RoundQueryPort.RoundContext round = requireRound(projectId, roundId);
        List<QaItem> items = qaItemRepository.findByRoundIdOrderBySortOrderAscIdAsc(roundId);
        if (items.isEmpty()) {
            throw new BusinessException(ErrorCode.QA_REQUIRED);
        }
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        String lockKey = "review:" + roundId;
        if (!aiLocks.add(lockKey)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        try {
            AiPrompt prompt = reviewContextBuilder.build(projectId, round.name(), items);
            String result = aiInvocationService.invoke(prompt);
            if (result == null || result.isBlank()) {
                throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 未返回复盘内容");
            }
            RoundReview saved = completionService.applyReview(projectId, roundId,
                    result.trim(), prompt.userPrompt());
            return InterviewApiMapper.toReview(saved);
        }
        finally {
            aiLocks.remove(lockKey);
        }
    }

    @Transactional
    public ReviewResponse updateReview(long projectId, long roundId, String content) {
        requireRound(projectId, roundId);
        RoundReview review = reviewRepository.findByRoundId(roundId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REVIEW_NOT_FOUND));
        review.updateContent(content.trim());
        RoundReview saved = reviewRepository.save(review);
        projectQueryPort.touch(projectId);
        return InterviewApiMapper.toReview(saved);
    }

    private List<QaItemResponse> listQaInternal(long roundId) {
        List<QaItem> items = qaItemRepository.findByRoundIdOrderBySortOrderAscIdAsc(roundId);
        if (items.isEmpty()) {
            return List.of();
        }
        Map<Long, QaTranslation> translations = translationRepository
                .findByQaItemIdIn(items.stream().map(QaItem::getId).toList())
                .stream()
                .collect(Collectors.toMap(QaTranslation::getQaItemId, Function.identity(),
                        (left, right) -> left, LinkedHashMap::new));
        return items.stream()
                .map(item -> InterviewApiMapper.toQaItem(item, translations.get(item.getId())))
                .toList();
    }

    private RoundQueryPort.RoundContext requireRound(long projectId, long roundId) {
        return roundQueryPort.findRound(projectId, roundId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROUND_NOT_FOUND));
    }

    private QaItem requireQaItem(long roundId, long qaItemId) {
        return qaItemRepository.findByIdAndRoundId(qaItemId, roundId)
                .orElseThrow(() -> new BusinessException(ErrorCode.QA_ITEM_NOT_FOUND));
    }

    private int nextSortOrder(long roundId) {
        return qaItemRepository.findTopByRoundIdOrderBySortOrderDesc(roundId)
                .map(item -> item.getSortOrder() + 1)
                .orElse(0);
    }
}
