package com.jobflow.mock.infrastructure;

import com.jobflow.mock.domain.MockSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MockSessionJpaRepository extends JpaRepository<MockSession, Long> {

    Page<MockSession> findByStatus(String status, Pageable pageable);
}
