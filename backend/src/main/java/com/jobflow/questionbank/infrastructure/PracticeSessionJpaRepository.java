package com.jobflow.questionbank.infrastructure;

import java.util.Collection;
import java.util.List;

import com.jobflow.questionbank.domain.PracticeSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PracticeSessionJpaRepository extends JpaRepository<PracticeSession, Long> {

    /**
     * 历史列表只包含至少有一条作答记录的会话；空会话不展示。
     */
    @Query(value = """
            select s.id
            from PracticeSession s
            where exists (select 1 from PracticeAnswer a where a.sessionId = s.id)
              and (:examCode is null or s.examCode = :examCode)
            order by s.startedAt desc, s.id desc
            """,
            countQuery = """
            select count(s)
            from PracticeSession s
            where exists (select 1 from PracticeAnswer a where a.sessionId = s.id)
              and (:examCode is null or s.examCode = :examCode)
            """)
    Page<Long> findIdsWithAnswers(@Param("examCode") String examCode, Pageable pageable);

    List<PracticeSession> findByIdInOrderByStartedAtDesc(Collection<Long> ids);
}
