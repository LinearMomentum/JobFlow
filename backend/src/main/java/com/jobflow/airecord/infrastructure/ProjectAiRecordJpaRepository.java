package com.jobflow.airecord.infrastructure;

import java.util.List;
import java.util.Optional;

import com.jobflow.airecord.domain.ProjectAiRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectAiRecordJpaRepository extends JpaRepository<ProjectAiRecord, Long> {

    Page<ProjectAiRecord> findByProjectId(Long projectId, Pageable pageable);

    Page<ProjectAiRecord> findByProjectIdAndSceneType(Long projectId, String sceneType,
            Pageable pageable);

    long countByProjectId(Long projectId);

    Optional<ProjectAiRecord> findTopByProjectIdOrderByCreatedAtDesc(Long projectId);

    List<ProjectAiRecord> findByProjectIdNotOrderByCreatedAtDesc(Long projectId, Pageable pageable);

    List<ProjectAiRecord> findByProjectIdOrderByCreatedAtDesc(Long projectId, Pageable pageable);

    void deleteByProjectId(Long projectId);
}
