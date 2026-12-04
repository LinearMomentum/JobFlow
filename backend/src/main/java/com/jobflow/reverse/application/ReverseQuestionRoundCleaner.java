package com.jobflow.reverse.application;

import com.jobflow.common.query.RoundScopedDataCleaner;
import com.jobflow.reverse.infrastructure.ReverseQuestionJpaRepository;
import org.springframework.stereotype.Component;

@Component
public class ReverseQuestionRoundCleaner implements RoundScopedDataCleaner {

    private final ReverseQuestionJpaRepository questionRepository;

    public ReverseQuestionRoundCleaner(ReverseQuestionJpaRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    @Override
    public void deleteByRoundId(long roundId) {
        questionRepository.deleteByRoundId(roundId);
    }
}
