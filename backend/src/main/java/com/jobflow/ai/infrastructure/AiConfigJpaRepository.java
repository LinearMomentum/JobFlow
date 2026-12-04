package com.jobflow.ai.infrastructure;

import java.util.Optional;

import com.jobflow.ai.domain.AiConfig;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiConfigJpaRepository extends JpaRepository<AiConfig, Long> {

    Optional<AiConfig> findByConfigKey(String configKey);
}
