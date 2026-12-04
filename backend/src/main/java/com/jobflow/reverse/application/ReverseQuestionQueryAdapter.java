package com.jobflow.reverse.application;

import java.util.List;

import com.jobflow.common.query.ReverseQuestionQuery;
import com.jobflow.reverse.domain.ReverseQuestion;
import com.jobflow.reverse.infrastructure.ReverseQuestionJpaRepository;
import org.springframework.stereotype.Component;

@Component
public class ReverseQuestionQueryAdapter implements ReverseQuestionQuery {

    private final ReverseQuestionJpaRepository questionRepository;

    public ReverseQuestionQueryAdapter(ReverseQuestionJpaRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    @Override
    public List<ReverseQuestionView> findByRoundId(long roundId) {
        return questionRepository.findByRoundIdOrderBySortOrderAscIdAsc(roundId).stream()
                .map(this::toView)
                .toList();
    }

    private ReverseQuestionView toView(ReverseQuestion question) {
        return new ReverseQuestionView(question.getId(), question.getContent(),
                question.getNote(), question.getSortOrder());
    }
}
