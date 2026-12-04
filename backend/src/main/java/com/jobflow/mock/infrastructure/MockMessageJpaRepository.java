package com.jobflow.mock.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.jobflow.mock.domain.MockMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MockMessageJpaRepository extends JpaRepository<MockMessage, Long> {

    List<MockMessage> findByMockSessionIdOrderBySortOrderAscIdAsc(Long mockSessionId);

    List<MockMessage> findByMockSessionIdAndMessageTypeOrderBySortOrderAscIdAsc(
            Long mockSessionId, String messageType);

    Optional<MockMessage> findTopByMockSessionIdOrderBySortOrderDesc(Long mockSessionId);

    Optional<MockMessage> findByIdAndMockSessionId(Long id, Long mockSessionId);

    long countByMockSessionIdAndMessageType(Long mockSessionId, String messageType);

    @Query("""
            select m.mockSessionId as sessionId, count(m) as total
            from MockMessage m
            where m.mockSessionId in :sessionIds and m.messageType = 'answer'
            group by m.mockSessionId
            """)
    List<SessionAnswerCount> countAnswersBySessionIds(@Param("sessionIds") Collection<Long> sessionIds);

    interface SessionAnswerCount {

        Long getSessionId();

        Long getTotal();
    }
}
