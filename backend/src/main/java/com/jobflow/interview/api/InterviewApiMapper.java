package com.jobflow.interview.api;

import com.jobflow.interview.api.dto.QaItemResponse;
import com.jobflow.interview.api.dto.QaTranslationResponse;
import com.jobflow.interview.api.dto.ReviewResponse;
import com.jobflow.interview.domain.QaItem;
import com.jobflow.interview.domain.QaTranslation;
import com.jobflow.interview.domain.RoundReview;

public final class InterviewApiMapper {

    private InterviewApiMapper() {
    }

    public static QaItemResponse toQaItem(QaItem item, QaTranslation translation) {
        QaTranslationResponse translationResponse = translation == null
                ? null
                : new QaTranslationResponse(translation.getJpQuestionText(),
                        translation.getJpAnswerText(), translation.getUpdatedAt());
        return new QaItemResponse(item.getId(), item.getQuestionText(), item.getAnswerText(),
                item.getSortOrder(), translationResponse, item.getCreatedAt(),
                item.getUpdatedAt());
    }

    public static QaTranslationResponse toTranslation(QaTranslation translation) {
        return new QaTranslationResponse(translation.getJpQuestionText(),
                translation.getJpAnswerText(), translation.getUpdatedAt());
    }

    public static ReviewResponse toReview(RoundReview review) {
        return review == null ? null : new ReviewResponse(review.getRoundId(),
                review.getContent(), review.getGeneratedAt(), review.getUpdatedAt());
    }
}
