package com.jobflow.mock.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.jobflow.mock.domain.MockReport;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MockReportJpaRepository extends JpaRepository<MockReport, Long> {

    Optional<MockReport> findByMockSessionId(Long mockSessionId);

    boolean existsByMockSessionId(Long mockSessionId);

    List<MockReport> findByMockSessionIdIn(Collection<Long> mockSessionIds);
}
