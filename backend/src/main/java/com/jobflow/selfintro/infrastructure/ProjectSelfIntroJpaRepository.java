package com.jobflow.selfintro.infrastructure;

import java.util.List;
import java.util.Optional;

import com.jobflow.selfintro.domain.ProjectSelfIntro;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectSelfIntroJpaRepository extends JpaRepository<ProjectSelfIntro, Long> {

    Optional<ProjectSelfIntro> findByProjectId(Long projectId);

    boolean existsByProjectId(Long projectId);

    void deleteByProjectId(Long projectId);

    List<ProjectSelfIntro> findByProjectIdNotAndFinalContentIsNotNullOrderByUpdatedAtDesc(
            Long projectId, Pageable pageable);
}
