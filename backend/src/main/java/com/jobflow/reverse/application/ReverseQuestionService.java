package com.jobflow.reverse.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.jobflow.ai.application.AiInvocationService;
import com.jobflow.ai.context.ReverseQuestionContextBuilder;
import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.AiAvailabilityQuery;
import com.jobflow.common.query.AiRecordAppendPort;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.common.query.RoundQueryPort;
import com.jobflow.common.query.RoundReviewQuery;
import com.jobflow.reverse.api.ReverseQuestionApiMapper;
import com.jobflow.reverse.api.dto.ReverseQuestionListResponse;
import com.jobflow.reverse.api.dto.ReverseQuestionResponse;
import com.jobflow.reverse.api.dto.SaveReverseQuestionsRequest;
import com.jobflow.reverse.domain.ReverseQuestion;
import com.jobflow.reverse.infrastructure.ReverseQuestionJpaRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReverseQuestionService {

    private static final int MAX_ITEMS = 100;
    private static final int MAX_TEXT_LENGTH = 20_000;

    private final ReverseQuestionJpaRepository questionRepository;
    private final ProjectQueryPort projectQueryPort;
    private final RoundQueryPort roundQueryPort;
    private final ObjectProvider<RoundReviewQuery> reviewQueryProvider;
    private final AiAvailabilityQuery aiAvailabilityQuery;
    private final AiInvocationService aiInvocationService;
    private final ReverseQuestionContextBuilder contextBuilder;
    private final AiRecordAppendPort aiRecordAppendPort;
    private final Set<String> aiLocks = ConcurrentHashMap.newKeySet();

    public ReverseQuestionService(ReverseQuestionJpaRepository questionRepository,
            ProjectQueryPort projectQueryPort, RoundQueryPort roundQueryPort,
            ObjectProvider<RoundReviewQuery> reviewQueryProvider,
            AiAvailabilityQuery aiAvailabilityQuery, AiInvocationService aiInvocationService,
            ReverseQuestionContextBuilder contextBuilder, AiRecordAppendPort aiRecordAppendPort) {
        this.questionRepository = questionRepository;
        this.projectQueryPort = projectQueryPort;
        this.roundQueryPort = roundQueryPort;
        this.reviewQueryProvider = reviewQueryProvider;
        this.aiAvailabilityQuery = aiAvailabilityQuery;
        this.aiInvocationService = aiInvocationService;
        this.contextBuilder = contextBuilder;
        this.aiRecordAppendPort = aiRecordAppendPort;
    }

    @Transactional(readOnly = true)
    public ReverseQuestionListResponse get(long projectId, long roundId) {
        RoundQueryPort.RoundContext round = requireRound(projectId, roundId);
        ProjectQueryPort.ProjectContext project = requireProjectContext(projectId);
        List<RoundQueryPort.RoundContext> rounds = roundQueryPort.findRounds(projectId);
        RoundQueryPort.RoundContext previousRound = previousRound(rounds, round);

        Optional<RoundReviewQuery.RoundReview> previousReview = previousRound == null
                ? Optional.empty()
                : findReview(previousRound.id());

        boolean canGenerate = round.roundNo() == 1 && prerequisiteMet(project);
        String generateBlockedReason;
        if (round.roundNo() != 1) {
            generateBlockedReason = "NOT_FIRST_ROUND";
        }
        else if (!canGenerate) {
            generateBlockedReason = "REVERSE_PREREQUISITE_MISSING";
        }
        else {
            generateBlockedReason = null;
        }

        boolean canRewrite = round.roundNo() > 1 && previousRound != null
                && previousReview.isPresent();
        String rewriteBlockedReason;
        if (round.roundNo() == 1) {
            rewriteBlockedReason = "FIRST_ROUND";
        }
        else if (previousReview.isEmpty()) {
            rewriteBlockedReason = "PREVIOUS_REVIEW_REQUIRED";
        }
        else {
            rewriteBlockedReason = null;
        }

        List<ReverseQuestionResponse> items =
                questionRepository.findByRoundIdOrderBySortOrderAscIdAsc(roundId).stream()
                        .map(ReverseQuestionApiMapper::toResponse)
                        .toList();

        return new ReverseQuestionListResponse(items, canGenerate, generateBlockedReason,
                canRewrite, rewriteBlockedReason,
                previousRound == null ? null : previousRound.id(), previousReview.isPresent());
    }

    @Transactional
    public List<ReverseQuestionResponse> save(long projectId, long roundId,
            List<SaveReverseQuestionsRequest.Item> items) {
        requireRound(projectId, roundId);
        validateItems(items);

        questionRepository.deleteByRoundId(roundId);
        List<ReverseQuestion> entities = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            SaveReverseQuestionsRequest.Item item = items.get(index);
            int sortOrder = item.sortOrder() == null ? index : item.sortOrder();
            entities.add(ReverseQuestion.create(roundId, sortOrder, item.content().trim(),
                    trimToNull(item.note())));
        }
        List<ReverseQuestion> saved = entities.isEmpty()
                ? List.of()
                : questionRepository.saveAll(entities);
        projectQueryPort.touch(projectId);
        return saved.stream().map(ReverseQuestionApiMapper::toResponse).toList();
    }

    public List<String> generateCandidates(long projectId, long roundId) {
        RoundQueryPort.RoundContext round = requireRound(projectId, roundId);
        if (round.roundNo() != 1) {
            throw new BusinessException(ErrorCode.REVERSE_ACTION_NOT_APPLICABLE);
        }
        ProjectQueryPort.ProjectContext project = requireProjectContext(projectId);
        if (!prerequisiteMet(project)) {
            throw new BusinessException(ErrorCode.REVERSE_PREREQUISITE_MISSING);
        }
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }

        String lockKey = "candidates:" + roundId;
        if (!aiLocks.add(lockKey)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        try {
            AiPrompt prompt = contextBuilder.buildCandidates(project);
            String result = aiInvocationService.invoke(prompt);
            List<String> candidates = ReverseQuestionTextParser.parse(result);
            aiRecordAppendPort.append(projectId, "reverse_question_initial",
                    prompt.userPrompt(), result);
            projectQueryPort.touch(projectId);
            return candidates;
        }
        finally {
            aiLocks.remove(lockKey);
        }
    }

    public List<String> rewrite(long projectId, long roundId) {
        RoundQueryPort.RoundContext round = requireRound(projectId, roundId);
        if (round.roundNo() == 1) {
            throw new BusinessException(ErrorCode.REVERSE_ACTION_NOT_APPLICABLE);
        }
        ProjectQueryPort.ProjectContext project = requireProjectContext(projectId);
        List<RoundQueryPort.RoundContext> rounds = roundQueryPort.findRounds(projectId);
        RoundQueryPort.RoundContext previousRound = previousRound(rounds, round);
        Optional<RoundReviewQuery.RoundReview> previousReview = previousRound == null
                ? Optional.empty()
                : findReview(previousRound.id());
        if (previousRound == null || previousReview.isEmpty()) {
            throw new BusinessException(ErrorCode.PREVIOUS_REVIEW_REQUIRED);
        }
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }

        String lockKey = "rewrite:" + roundId;
        if (!aiLocks.add(lockKey)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        try {
            List<String> previousQuestions =
                    questionRepository.findByRoundIdOrderBySortOrderAscIdAsc(previousRound.id())
                            .stream()
                            .map(ReverseQuestion::getContent)
                            .toList();
            AiPrompt prompt = contextBuilder.buildRewrite(project, previousRound.name(),
                    previousQuestions, previousReview.get().content());
            String result = aiInvocationService.invoke(prompt);
            List<String> rewritten = ReverseQuestionTextParser.parse(result);
            aiRecordAppendPort.append(projectId, "reverse_question_rewrite",
                    prompt.userPrompt(), result);
            projectQueryPort.touch(projectId);
            return rewritten;
        }
        finally {
            aiLocks.remove(lockKey);
        }
    }

    private RoundQueryPort.RoundContext requireRound(long projectId, long roundId) {
        return roundQueryPort.findRound(projectId, roundId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROUND_NOT_FOUND));
    }

    private ProjectQueryPort.ProjectContext requireProjectContext(long projectId) {
        return projectQueryPort.findContext(projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));
    }

    private RoundQueryPort.RoundContext previousRound(List<RoundQueryPort.RoundContext> rounds,
            RoundQueryPort.RoundContext round) {
        return rounds.stream()
                .filter(candidate -> candidate.roundNo() == round.roundNo() - 1)
                .findFirst()
                .orElse(null);
    }

    private Optional<RoundReviewQuery.RoundReview> findReview(long roundId) {
        RoundReviewQuery query = reviewQueryProvider.getIfAvailable();
        return query == null ? Optional.empty() : query.findByRoundId(roundId);
    }

    private boolean prerequisiteMet(ProjectQueryPort.ProjectContext project) {
        if ("case_interview".equals(project.projectType())) {
            return nonBlank(project.caseTitle()) && nonBlank(project.caseDescription());
        }
        return nonBlank(project.jobTitle()) && nonBlank(project.jobDescription());
    }

    private boolean nonBlank(String value) {
        return value != null && !value.isBlank();
    }

    private void validateItems(List<SaveReverseQuestionsRequest.Item> items) {
        if (items == null || items.size() > MAX_ITEMS) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "逆质问条目最多 " + MAX_ITEMS + " 条");
        }
        for (SaveReverseQuestionsRequest.Item item : items) {
            if (item.content() == null || item.content().isBlank()) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "逆质问内容不能为空");
            }
            if (item.content().length() > MAX_TEXT_LENGTH) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                        "逆质问内容长度不能超过 " + MAX_TEXT_LENGTH + " 个字符");
            }
            if (item.note() != null && item.note().length() > MAX_TEXT_LENGTH) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                        "备注长度不能超过 " + MAX_TEXT_LENGTH + " 个字符");
            }
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
