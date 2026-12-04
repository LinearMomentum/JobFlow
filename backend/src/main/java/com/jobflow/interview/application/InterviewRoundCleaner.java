package com.jobflow.interview.application;

import java.util.List;

import com.jobflow.common.query.RoundScopedDataCleaner;
import com.jobflow.interview.domain.QaItem;
import com.jobflow.interview.infrastructure.QaItemJpaRepository;
import com.jobflow.interview.infrastructure.QaTranslationJpaRepository;
import com.jobflow.interview.infrastructure.RoundReviewJpaRepository;
import org.springframework.stereotype.Component;

@Component
public class InterviewRoundCleaner implements RoundScopedDataCleaner {

    private final QaItemJpaRepository qaItemRepository;
    private final QaTranslationJpaRepository translationRepository;
    private final RoundReviewJpaRepository reviewRepository;

    public InterviewRoundCleaner(QaItemJpaRepository qaItemRepository,
            QaTranslationJpaRepository translationRepository,
            RoundReviewJpaRepository reviewRepository) {
        this.qaItemRepository = qaItemRepository;
        this.translationRepository = translationRepository;
        this.reviewRepository = reviewRepository;
    }

    @Override
    public void deleteByRoundId(long roundId) {
        List<QaItem> items = qaItemRepository.findByRoundIdOrderBySortOrderAscIdAsc(roundId);
        List<Long> ids = items.stream().map(QaItem::getId).toList();
        if (!ids.isEmpty()) {
            translationRepository.deleteByQaItemIdIn(ids);
        }
        qaItemRepository.deleteByRoundId(roundId);
        reviewRepository.deleteByRoundId(roundId);
    }
}
