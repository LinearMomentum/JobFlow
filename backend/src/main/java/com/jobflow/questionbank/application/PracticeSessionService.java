package com.jobflow.questionbank.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.web.PageResponse;
import com.jobflow.questionbank.api.QuestionBankApiMapper;
import com.jobflow.questionbank.api.dto.CategoryPracticeStatResponse;
import com.jobflow.questionbank.api.dto.CheckResultResponse;
import com.jobflow.questionbank.api.dto.ExamPracticeStatResponse;
import com.jobflow.questionbank.api.dto.PracticeAnswerDetailResponse;
import com.jobflow.questionbank.api.dto.PracticeQuestionResponse;
import com.jobflow.questionbank.api.dto.PracticeSessionDetailResponse;
import com.jobflow.questionbank.api.dto.PracticeSessionSummaryResponse;
import com.jobflow.questionbank.api.dto.PracticeStatsResponse;
import com.jobflow.questionbank.api.dto.StartPracticeSessionRequest;
import com.jobflow.questionbank.api.dto.StartPracticeSessionResponse;
import com.jobflow.questionbank.api.dto.SubmitPracticeAnswerRequest;
import com.jobflow.questionbank.domain.ExamCode;
import com.jobflow.questionbank.domain.PracticeAnswer;
import com.jobflow.questionbank.domain.PracticeSession;
import com.jobflow.questionbank.domain.Question;
import com.jobflow.questionbank.domain.QuestionPassage;
import com.jobflow.questionbank.domain.WrongItem;
import com.jobflow.questionbank.infrastructure.PracticeAnswerJpaRepository;
import com.jobflow.questionbank.infrastructure.PracticeSessionJpaRepository;
import com.jobflow.questionbank.infrastructure.QuestionJpaRepository;
import com.jobflow.questionbank.infrastructure.QuestionPassageJpaRepository;
import com.jobflow.questionbank.infrastructure.WrongItemJpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * M7 练习会话与历史：未刷优先出题、作答记录、覆盖率与正确率统计。
 */
@Service
public class PracticeSessionService {

    private static final int MAX_CATEGORY_LENGTH = 100;
    private static final int DEFAULT_PRACTICE_LIMIT = 500;
    private static final int MAX_PRACTICE_LIMIT = 500;
    private static final Set<String> PRACTICE_MODES = Set.of(
            PracticeSession.MODE_RANDOM,
            PracticeSession.MODE_CATEGORY,
            PracticeSession.MODE_WRONG);

    private final PracticeSessionJpaRepository sessionRepository;
    private final PracticeAnswerJpaRepository answerRepository;
    private final QuestionJpaRepository questionRepository;
    private final QuestionPassageJpaRepository passageRepository;
    private final WrongItemJpaRepository wrongItemRepository;

    public PracticeSessionService(PracticeSessionJpaRepository sessionRepository,
            PracticeAnswerJpaRepository answerRepository,
            QuestionJpaRepository questionRepository,
            QuestionPassageJpaRepository passageRepository,
            WrongItemJpaRepository wrongItemRepository) {
        this.sessionRepository = sessionRepository;
        this.answerRepository = answerRepository;
        this.questionRepository = questionRepository;
        this.passageRepository = passageRepository;
        this.wrongItemRepository = wrongItemRepository;
    }

    @Transactional
    public StartPracticeSessionResponse start(StartPracticeSessionRequest request) {
        String examCode = request.examCode() == null ? null : request.examCode().trim();
        requireExamCode(examCode);
        String mode = request.mode() == null ? null : request.mode().trim();
        if (mode == null || !PRACTICE_MODES.contains(mode)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "mode 必须为 random / category / wrong");
        }
        int limit = request.limit() == null ? DEFAULT_PRACTICE_LIMIT : request.limit();
        if (limit < 1 || limit > MAX_PRACTICE_LIMIT) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "limit 必须在 1 到 " + MAX_PRACTICE_LIMIT + " 之间");
        }

        String category = null;
        if (PracticeSession.MODE_CATEGORY.equals(mode)) {
            category = request.category() == null ? null : request.category().trim();
            if (category == null || category.isBlank()) {
                throw new BusinessException(ErrorCode.CATEGORY_REQUIRED);
            }
            if (category.length() > MAX_CATEGORY_LENGTH) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                        "category 长度不能超过 " + MAX_CATEGORY_LENGTH + " 个字符");
            }
        }

        List<Question> selected = switch (mode) {
            case PracticeSession.MODE_CATEGORY ->
                    questionRepository.findUnseenFirstCategoryForPractice(examCode, category, limit);
            case PracticeSession.MODE_WRONG ->
                    questionRepository.findWrongForPractice(examCode, limit);
            default -> questionRepository.findUnseenFirstRandomForPractice(examCode, limit);
        };
        if (selected.isEmpty()) {
            return new StartPracticeSessionResponse(null, List.of());
        }

        List<Question> ordered = orderByPassageGroup(selected);
        Map<Long, QuestionPassage> passages = loadPassages(ordered);
        PracticeSession session = PracticeSession.create(examCode, mode, category, limit,
                ordered.size());
        sessionRepository.save(session);
        List<PracticeQuestionResponse> questions = ordered.stream()
                .map(question -> QuestionBankApiMapper.toPracticeQuestion(question,
                        passageOf(question, passages)))
                .toList();
        return new StartPracticeSessionResponse(session.getId(), questions);
    }

    @Transactional
    public CheckResultResponse submitAnswer(long sessionId, SubmitPracticeAnswerRequest request) {
        PracticeSession session = requireSession(sessionId);
        if (!PracticeSession.STATUS_IN_PROGRESS.equals(session.getStatus())) {
            throw new BusinessException(ErrorCode.PRACTICE_SESSION_ENDED);
        }
        Question question = questionRepository.findById(request.questionId())
                .orElseThrow(() -> new BusinessException(ErrorCode.QUESTION_NOT_FOUND));
        validateQuestionInSession(session, question);
        String selectedAnswer = normalizeAnswer(request.selectedAnswer(), question);

        Optional<PracticeAnswer> existing = answerRepository
                .findBySessionIdAndQuestionId(sessionId, question.getId());
        if (existing.isPresent()) {
            return existingResult(question, existing.get());
        }

        boolean correct = question.getAnswer().equalsIgnoreCase(selectedAnswer);
        answerRepository.save(PracticeAnswer.create(sessionId, question.getId(), selectedAnswer,
                correct));
        Long wrongItemId = correct ? null : upsertWrongItem(question.getId());
        return new CheckResultResponse(correct, question.getAnswer(), question.getExplanation(),
                question.getAiExplanation(), wrongItemId);
    }

    @Transactional
    public PracticeSessionSummaryResponse end(long sessionId) {
        PracticeSession session = requireSession(sessionId);
        if (session.end(Instant.now())) {
            sessionRepository.save(session);
        }
        return summary(session);
    }

    @Transactional(readOnly = true)
    public PageResponse<PracticeSessionSummaryResponse> list(String examCode, int page,
            int pageSize) {
        String normalizedExamCode = normalizeExamCodeOrNull(examCode);
        Pageable pageable = PageRequest.of(page - 1, pageSize);
        Page<Long> idPage = sessionRepository.findIdsWithAnswers(normalizedExamCode, pageable);
        if (idPage.isEmpty()) {
            return PageResponse.of(List.of(), page, pageSize, idPage.getTotalElements());
        }
        List<Long> ids = idPage.getContent();
        Map<Long, PracticeSession> sessions = sessionRepository
                .findByIdInOrderByStartedAtDesc(ids).stream()
                .collect(Collectors.toMap(PracticeSession::getId, session -> session));
        Map<Long, PracticeAnswerJpaRepository.SessionCount> counts = answerRepository
                .countBySessionIds(ids).stream()
                .collect(Collectors.toMap(
                        PracticeAnswerJpaRepository.SessionCount::getSessionId,
                        count -> count));
        List<PracticeSessionSummaryResponse> items = ids.stream()
                .map(id -> sessions.get(id))
                .filter(Objects::nonNull)
                .map(session -> toSummary(session, counts.get(session.getId())))
                .toList();
        return PageResponse.of(items, page, pageSize, idPage.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PracticeSessionDetailResponse detail(long sessionId) {
        PracticeSession session = requireSession(sessionId);
        List<PracticeAnswer> answers = answerRepository
                .findBySessionIdOrderByAnsweredAtAscIdAsc(sessionId);
        List<Long> questionIds = answers.stream()
                .map(PracticeAnswer::getQuestionId)
                .distinct()
                .toList();
        Map<Long, Question> questions = questionIds.isEmpty() ? Map.of()
                : questionRepository.findAllById(questionIds).stream()
                        .collect(Collectors.toMap(Question::getId, question -> question));
        List<PracticeAnswerDetailResponse> answerDetails = answers.stream()
                .map(answer -> toAnswerDetail(answer, questions.get(answer.getQuestionId())))
                .filter(Objects::nonNull)
                .toList();
        long correctCount = answers.stream().filter(PracticeAnswer::isCorrect).count();
        return new PracticeSessionDetailResponse(
                toSummary(session, answers.size(), correctCount), answerDetails);
    }

    @Transactional(readOnly = true)
    public PracticeStatsResponse stats() {
        Map<String, PracticeAnswerJpaRepository.ExamStatView> examStats = new HashMap<>();
        for (PracticeAnswerJpaRepository.ExamStatView row : answerRepository.findExamStats()) {
            examStats.put(row.getExamCode(), row);
        }
        List<ExamPracticeStatResponse> exams = ExamCode.ALL.stream()
                .map(examCode -> toExamStat(examCode, examStats.get(examCode)))
                .toList();
        List<CategoryPracticeStatResponse> categories = answerRepository.findCategoryStats()
                .stream()
                .map(this::toCategoryStat)
                .toList();
        return new PracticeStatsResponse(exams, categories);
    }

    private void validateQuestionInSession(PracticeSession session, Question question) {
        if (!session.getExamCode().equals(question.getExamCode())) {
            throw new BusinessException(ErrorCode.PRACTICE_QUESTION_MISMATCH);
        }
        if (PracticeSession.MODE_CATEGORY.equals(session.getMode())
                && !Objects.equals(session.getCategory(), question.getCategory())) {
            throw new BusinessException(ErrorCode.PRACTICE_QUESTION_MISMATCH);
        }
        if (PracticeSession.MODE_WRONG.equals(session.getMode())
                && !wrongItemRepository.existsByQuestionId(question.getId())) {
            throw new BusinessException(ErrorCode.PRACTICE_QUESTION_MISMATCH);
        }
    }

    private String normalizeAnswer(String selectedAnswer, Question question) {
        String normalized = selectedAnswer == null
                ? null
                : selectedAnswer.trim().toUpperCase(Locale.ROOT);
        if (normalized == null || !normalized.matches("[A-J]")) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "答案必须为 A〜J");
        }
        if (normalized.charAt(0) - 'A' >= question.getOptions().size()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "答案超出了题目选项范围");
        }
        return normalized;
    }

    private CheckResultResponse existingResult(Question question, PracticeAnswer answer) {
        Long wrongItemId = answer.isCorrect() ? null
                : wrongItemRepository.findByQuestionId(question.getId())
                        .map(WrongItem::getId)
                        .orElse(null);
        return new CheckResultResponse(answer.isCorrect(), question.getAnswer(),
                question.getExplanation(), question.getAiExplanation(), wrongItemId);
    }

    private Long upsertWrongItem(long questionId) {
        WrongItem wrongItem = wrongItemRepository.findByQuestionId(questionId)
                .orElseGet(() -> wrongItemRepository.save(WrongItem.create(questionId)));
        return wrongItem.getId();
    }

    private PracticeSession requireSession(long sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PRACTICE_SESSION_NOT_FOUND));
    }

    private PracticeSessionSummaryResponse summary(PracticeSession session) {
        long answeredCount = answerRepository.countBySessionId(session.getId());
        long correctCount = answerRepository.countBySessionIdAndCorrectTrue(session.getId());
        return toSummary(session, answeredCount, correctCount);
    }

    private PracticeSessionSummaryResponse toSummary(PracticeSession session,
            PracticeAnswerJpaRepository.SessionCount count) {
        long answered = count == null ? 0 : value(count.getAnsweredCount());
        long correct = count == null ? 0 : value(count.getCorrectCount());
        return toSummary(session, answered, correct);
    }

    private PracticeSessionSummaryResponse toSummary(PracticeSession session, long answered,
            long correct) {
        return new PracticeSessionSummaryResponse(session.getId(), session.getExamCode(),
                session.getMode(), session.getCategory(), session.getStatus(),
                session.getStartedAt(), session.getEndedAt(), session.getRequestedLimit(),
                session.getQuestionCount(), answered, correct, rate(correct, answered));
    }

    private PracticeAnswerDetailResponse toAnswerDetail(PracticeAnswer answer, Question question) {
        if (question == null) {
            return null;
        }
        List<String> options = question.getOptions();
        return new PracticeAnswerDetailResponse(question.getId(), question.getCategory(),
                question.getSourceSection(), question.getQuestionText(), answer.getSelectedAnswer(),
                optionText(options, answer.getSelectedAnswer()), question.getAnswer(),
                optionText(options, question.getAnswer()), answer.isCorrect(),
                answer.getAnsweredAt());
    }

    private String optionText(List<String> options, String letter) {
        if (letter == null || letter.length() != 1) {
            return null;
        }
        int index = letter.charAt(0) - 'A';
        return index >= 0 && index < options.size() ? options.get(index) : null;
    }

    private ExamPracticeStatResponse toExamStat(String examCode,
            PracticeAnswerJpaRepository.ExamStatView row) {
        long total = row == null ? 0 : value(row.getTotalQuestions());
        long practiced = row == null ? 0 : value(row.getPracticedQuestions());
        long answers = row == null ? 0 : value(row.getTotalAnswers());
        long correct = row == null ? 0 : value(row.getCorrectAnswers());
        return new ExamPracticeStatResponse(examCode, total, practiced, total - practiced,
                rate(practiced, total), answers, correct, rate(correct, answers));
    }

    private CategoryPracticeStatResponse toCategoryStat(
            PracticeAnswerJpaRepository.CategoryStatView row) {
        long total = value(row.getTotalQuestions());
        long practiced = value(row.getPracticedQuestions());
        long answers = value(row.getTotalAnswers());
        long correct = value(row.getCorrectAnswers());
        return new CategoryPracticeStatResponse(row.getExamCode(), row.getCategory(), total,
                practiced, total - practiced, rate(practiced, total), answers, correct,
                rate(correct, answers));
    }

    private long value(Long value) {
        return value == null ? 0L : value;
    }

    private double rate(long numerator, long denominator) {
        return denominator <= 0 ? 0.0 : (double) numerator / denominator;
    }

    private String normalizeExamCodeOrNull(String examCode) {
        if (examCode == null || examCode.isBlank()) {
            return null;
        }
        String normalized = examCode.trim();
        requireExamCode(normalized);
        return normalized;
    }

    private void requireExamCode(String examCode) {
        if (examCode == null || !ExamCode.isValid(examCode)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "examCode 必须为 ap / fe / toeic / spi / jlpt_n1");
        }
    }

    private Map<Long, QuestionPassage> loadPassages(List<Question> questions) {
        List<Long> passageIds = questions.stream()
                .map(Question::getPassageId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (passageIds.isEmpty()) {
            return Map.of();
        }
        return passageRepository.findAllById(passageIds).stream()
                .collect(Collectors.toMap(QuestionPassage::getId, passage -> passage));
    }

    private QuestionPassage passageOf(Question question, Map<Long, QuestionPassage> passages) {
        return question.getPassageId() == null ? null : passages.get(question.getPassageId());
    }

    private List<Question> orderByPassageGroup(List<Question> questions) {
        Map<String, List<Question>> groups = new LinkedHashMap<>();
        for (Question question : questions) {
            String key = question.getPassageId() == null
                    ? "question:" + question.getId()
                    : "passage:" + question.getPassageId();
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(question);
        }
        return groups.values().stream()
                .flatMap(group -> group.stream().sorted(Comparator.comparing(Question::getId)))
                .toList();
    }
}
