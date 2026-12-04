package com.jobflow.qualification.infrastructure;

import com.jobflow.qualification.domain.Qualification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QualificationJpaRepository extends JpaRepository<Qualification, Long> {
}
