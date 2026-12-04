package com.jobflow.questionbank.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.jobflow.questionbank.domain.WrongItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WrongItemJpaRepository extends JpaRepository<WrongItem, Long> {

    Optional<WrongItem> findByQuestionId(Long questionId);

    boolean existsByQuestionId(Long questionId);

    @Query("""
            select q.examCode as examCode, count(w) as total
            from WrongItem w, Question q
            where w.questionId = q.id
            group by q.examCode
            """)
    List<ExamCount> countByExamCode();

    @Query(value = """
            select w.id as id, w.questionId as questionId, q.examCode as examCode,
                   q.category as category, q.questionText as questionText,
                   w.createdAt as createdAt
            from WrongItem w, Question q
            where w.questionId = q.id and (:examCode is null or q.examCode = :examCode)
            order by w.createdAt desc, w.id desc
            """,
            countQuery = """
            select count(w)
            from WrongItem w, Question q
            where w.questionId = q.id and (:examCode is null or q.examCode = :examCode)
            """)
    Page<WrongItemView> findPage(@Param("examCode") String examCode, Pageable pageable);

    interface ExamCount {

        String getExamCode();

        Long getTotal();
    }

    interface WrongItemView {

        Long getId();

        Long getQuestionId();

        String getExamCode();

        String getCategory();

        String getQuestionText();

        Instant getCreatedAt();
    }
}
