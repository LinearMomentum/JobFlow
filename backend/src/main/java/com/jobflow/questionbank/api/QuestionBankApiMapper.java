package com.jobflow.questionbank.api;

import com.jobflow.questionbank.api.dto.PassageResponse;
import com.jobflow.questionbank.api.dto.PracticeQuestionResponse;
import com.jobflow.questionbank.api.dto.QuestionDetailResponse;
import com.jobflow.questionbank.api.dto.WrongItemResponse;
import com.jobflow.questionbank.domain.Question;
import com.jobflow.questionbank.domain.QuestionImageUrls;
import com.jobflow.questionbank.domain.QuestionPassage;
import com.jobflow.questionbank.infrastructure.WrongItemJpaRepository;

public final class QuestionBankApiMapper {

    private QuestionBankApiMapper() {
    }

    public static PracticeQuestionResponse toPracticeQuestion(Question question,
            QuestionPassage passage) {
        return new PracticeQuestionResponse(question.getId(), question.getExamCode(),
                question.getCategory(), toPassage(passage), question.getQuestionText(),
                question.getOptionA(), question.getOptionB(), question.getOptionC(),
                question.getOptionD(), question.getOptions(),
                QuestionImageUrls.parse(question.getImageUrls()), question.getUpdatedAt());
    }

    public static QuestionDetailResponse toDetail(Question question, QuestionPassage passage) {
        return new QuestionDetailResponse(question.getId(), question.getExamCode(),
                question.getSourceSection(), question.getSourceYear(),
                question.getSourceQuestionNo(), question.getCategory(), toPassage(passage),
                question.getQuestionText(), question.getOptionA(), question.getOptionB(),
                question.getOptionC(), question.getOptionD(), question.getOptions(),
                question.getAnswer(), question.getExplanation(), question.getAiExplanation(),
                QuestionImageUrls.parse(question.getImageUrls()), question.getCreatedAt(),
                question.getUpdatedAt());
    }

    private static PassageResponse toPassage(QuestionPassage passage) {
        if (passage == null) {
            return null;
        }
        return new PassageResponse(passage.getId(), passage.getPassageText(),
                QuestionImageUrls.parse(passage.getPassageImageUrls()));
    }

    public static WrongItemResponse toWrongItem(WrongItemJpaRepository.WrongItemView view) {
        return new WrongItemResponse(view.getId(), view.getQuestionId(), view.getExamCode(),
                view.getCategory(), view.getQuestionText(), view.getCreatedAt());
    }
}
