package com.jobflow.ai.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.jobflow.ai.domain.AiTask;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiTaskJpaRepository extends JpaRepository<AiTask, Long> {

    boolean existsByProjectIdAndTaskTypeAndStatusIn(Long projectId, String taskType,
            Collection<String> statuses);

    List<AiTask> findByProjectIdAndTaskTypeAndStatusIn(Long projectId, String taskType,
            Collection<String> statuses);

    List<AiTask> findByProjectIdAndStatusIn(Long projectId, Collection<String> statuses);

    Optional<AiTask> findTopByProjectIdAndTaskTypeOrderByIdDesc(Long projectId, String taskType);

    Optional<AiTask> findTopByTargetTypeAndTargetIdAndTaskTypeOrderByIdDesc(
            String targetType, Long targetId, String taskType);

    boolean existsByTargetTypeAndTargetIdAndTaskTypeAndStatusIn(
            String targetType, Long targetId, String taskType, Collection<String> statuses);

    boolean existsByTargetTypeAndTargetIdAndStatusIn(
            String targetType, Long targetId, Collection<String> statuses);

    List<AiTask> findByTargetTypeAndTargetIdInAndTaskTypeOrderByIdDesc(
            String targetType, Collection<Long> targetIds, String taskType);

    List<AiTask> findByStatusIn(Collection<String> statuses);
}
