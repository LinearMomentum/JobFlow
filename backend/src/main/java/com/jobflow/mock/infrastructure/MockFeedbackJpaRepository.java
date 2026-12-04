package com.jobflow.mock.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.jobflow.mock.domain.MockFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MockFeedbackJpaRepository extends JpaRepository<MockFeedback, Long> {

    Optional<MockFeedback> findByMockSessionId(Long mockSessionId);

    boolean existsByMockSessionId(Long mockSessionId);

    List<MockFeedback> findByMockSessionIdIn(Collection<Long> mockSessionIds);
}
