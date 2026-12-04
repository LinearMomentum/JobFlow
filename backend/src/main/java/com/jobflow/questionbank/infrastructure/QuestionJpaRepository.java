package com.jobflow.questionbank.infrastructure;

import java.util.Collection;
import java.util.List;

import com.jobflow.questionbank.domain.Question;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionJpaRepository extends JpaRepository<Question, Long> {

    @Query("""
            select q.examCode as examCode, count(q) as total
            from Question q
            group by q.examCode
            """)
    List<ExamCount> countByExamCode();

    @Query("""
            select q.category as category, count(q) as total
            from Question q
            where q.examCode = :examCode and q.category is not null and q.category <> ''
            group by q.category
            order by q.category asc
            """)
    List<CategoryCount> findCategories(@Param("examCode") String examCode);

    List<Question> findByExamCodeInAndExternalIdIsNotNull(
            @Param("examCodes") Collection<String> examCodes);

    /**
     * 未作答题目优先；已作答题目按最久未练排序，最后用随机打散同组。
     */
    @Query(value = """
            select q.* from question q
            left join (
                select question_id, max(answered_at) as last_answered_at
                from practice_answer
                group by question_id
            ) pa on pa.question_id = q.id
            where q.exam_code = :examCode
            order by (pa.last_answered_at is not null) asc,
                     pa.last_answered_at asc nulls last,
                     random()
            limit :limit
            """, nativeQuery = true)
    List<Question> findUnseenFirstRandomForPractice(@Param("examCode") String examCode,
            @Param("limit") int limit);

    @Query(value = """
            select q.* from question q
            left join (
                select question_id, max(answered_at) as last_answered_at
                from practice_answer
                group by question_id
            ) pa on pa.question_id = q.id
            where q.exam_code = :examCode and q.category = :category
            order by (pa.last_answered_at is not null) asc,
                     pa.last_answered_at asc nulls last,
                     random()
            limit :limit
            """, nativeQuery = true)
    List<Question> findUnseenFirstCategoryForPractice(@Param("examCode") String examCode,
            @Param("category") String category, @Param("limit") int limit);

    @Query(value = """
            select q.* from question q
            join wrong_item w on w.question_id = q.id
            where q.exam_code = :examCode
            order by random()
            limit :limit
            """, nativeQuery = true)
    List<Question> findWrongForPractice(@Param("examCode") String examCode,
            @Param("limit") int limit);

    interface ExamCount {

        String getExamCode();

        Long getTotal();
    }

    interface CategoryCount {

        String getCategory();

        Long getTotal();
    }

}
