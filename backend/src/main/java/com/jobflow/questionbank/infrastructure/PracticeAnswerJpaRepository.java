package com.jobflow.questionbank.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.jobflow.questionbank.domain.PracticeAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PracticeAnswerJpaRepository extends JpaRepository<PracticeAnswer, Long> {

    Optional<PracticeAnswer> findBySessionIdAndQuestionId(Long sessionId, Long questionId);

    List<PracticeAnswer> findBySessionIdOrderByAnsweredAtAscIdAsc(Long sessionId);

    long countBySessionId(Long sessionId);

    long countBySessionIdAndCorrectTrue(Long sessionId);

    @Query("""
            select a.sessionId as sessionId, count(a) as answeredCount,
                   sum(case when a.correct = true then 1 else 0 end) as correctCount
            from PracticeAnswer a
            where a.sessionId in :sessionIds
            group by a.sessionId
            """)
    List<SessionCount> countBySessionIds(@Param("sessionIds") Collection<Long> sessionIds);

    @Query(value = """
            select q.exam_code as "examCode",
                   count(distinct q.id) as "totalQuestions",
                   count(distinct pa.question_id) as "practicedQuestions",
                   count(pa.id) as "totalAnswers",
                   count(pa.id) filter (where pa.correct) as "correctAnswers"
            from question q
            left join practice_answer pa on pa.question_id = q.id
            group by q.exam_code
            """, nativeQuery = true)
    List<ExamStatView> findExamStats();

    @Query(value = """
            select q.exam_code as "examCode",
                   q.category as "category",
                   count(distinct q.id) as "totalQuestions",
                   count(distinct pa.question_id) as "practicedQuestions",
                   count(pa.id) as "totalAnswers",
                   count(pa.id) filter (where pa.correct) as "correctAnswers"
            from question q
            left join practice_answer pa on pa.question_id = q.id
            group by q.exam_code, q.category
            order by q.exam_code, q.category nulls last
            """, nativeQuery = true)
    List<CategoryStatView> findCategoryStats();

    interface SessionCount {

        Long getSessionId();

        Long getAnsweredCount();

        Long getCorrectCount();
    }

    interface ExamStatView {

        String getExamCode();

        Long getTotalQuestions();

        Long getPracticedQuestions();

        Long getTotalAnswers();

        Long getCorrectAnswers();
    }

    interface CategoryStatView {

        String getExamCode();

        String getCategory();

        Long getTotalQuestions();

        Long getPracticedQuestions();

        Long getTotalAnswers();

        Long getCorrectAnswers();
    }
}
