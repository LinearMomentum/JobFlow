package com.jobflow.questionbank.infrastructure;

import java.util.Collection;
import java.util.List;

import com.jobflow.questionbank.domain.QuestionPassage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionPassageJpaRepository extends JpaRepository<QuestionPassage, Long> {

    List<QuestionPassage> findByExamCodeInAndPassageKeyIn(Collection<String> examCodes,
            Collection<String> passageKeys);
}
