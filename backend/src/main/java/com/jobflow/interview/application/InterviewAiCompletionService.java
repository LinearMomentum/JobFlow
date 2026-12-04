package com.jobflow.interview.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import com.jobflow.common.query.AiRecordAppendPort;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.interview.domain.QaItem;
import com.jobflow.interview.domain.QaTranslation;
import com.jobflow.interview.domain.RoundReview;
import com.jobflow.interview.infrastructure.QaTranslationJpaRepository;
import com.jobflow.interview.infrastructure.RoundReviewJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * M4 AI 结果落库：业务结果与 M5 记录在同一事务内提交。
 */
@Service
public class InterviewAiCompletionService {

    private final QaTranslationJpaRepository translationRepository;
    private final RoundReviewJpaRepository reviewRepository;
    private final AiRecordAppendPort aiRecordAppendPort;
    private final ProjectQueryPort projectQueryPort;
    private final Clock clock;

    public InterviewAiCompletionService(QaTranslationJpaRepository translationRepository,
            RoundReviewJpaRepository reviewRepository, AiRecordAppendPort aiRecordAppendPort,
            ProjectQueryPort projectQueryPort, Clock clock) {
        this.translationRepository = translationRepository;
        this.reviewRepository = reviewRepository;
        this.aiRecordAppendPort = aiRecordAppendPort;
        this.projectQueryPort = projectQueryPort;
        this.clock = clock;
    }

    @Transactional
    public void applyTranslations(long projectId, List<QaItem> items,
            List<QaTranslationTextParser.Translation> translations, String triggerText,
            String rawResult) {
        for (int index = 0; index < items.size(); index++) {
            QaItem item = items.get(index);
            QaTranslationTextParser.Translation translated = translations.get(index);
            QaTranslation entity = translationRepository.findByQaItemId(item.getId())
                    .orElseGet(() -> QaTranslation.create(item.getId(),
                            translated.jpQuestionText(), translated.jpAnswerText()));
            entity.update(translated.jpQuestionText(), translated.jpAnswerText());
            translationRepository.save(entity);
        }
        aiRecordAppendPort.append(projectId, "qa_translation", triggerText, rawResult);
        projectQueryPort.touch(projectId);
    }

    @Transactional
    public RoundReview applyReview(long projectId, long roundId, String content,
            String triggerText) {
        Instant now = Instant.now(clock);
        RoundReview review = reviewRepository.findByRoundId(roundId)
                .orElseGet(() -> RoundReview.create(roundId, content, now));
        review.regenerate(content, now);
        RoundReview saved = reviewRepository.save(review);
        aiRecordAppendPort.append(projectId, "interview_review", triggerText, content);
        projectQueryPort.touch(projectId);
        return saved;
    }
}
