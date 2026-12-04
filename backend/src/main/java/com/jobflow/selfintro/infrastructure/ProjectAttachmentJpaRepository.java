package com.jobflow.selfintro.infrastructure;

import java.util.List;
import java.util.Optional;

import com.jobflow.selfintro.domain.ProjectAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectAttachmentJpaRepository extends JpaRepository<ProjectAttachment, Long> {

    List<ProjectAttachment> findByProjectIdOrderByCreatedAtDesc(Long projectId);

    Optional<ProjectAttachment> findByIdAndProjectId(Long id, Long projectId);

    void deleteByProjectId(Long projectId);
}
