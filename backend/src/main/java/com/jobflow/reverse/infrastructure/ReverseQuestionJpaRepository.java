package com.jobflow.reverse.infrastructure;

import java.util.List;

import com.jobflow.reverse.domain.ReverseQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReverseQuestionJpaRepository extends JpaRepository<ReverseQuestion, Long> {

    List<ReverseQuestion> findByRoundIdOrderBySortOrderAscIdAsc(Long roundId);

    void deleteByRoundId(Long roundId);
}
