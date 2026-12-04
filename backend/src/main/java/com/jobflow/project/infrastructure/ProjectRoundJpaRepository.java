package com.jobflow.project.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.jobflow.project.domain.ProjectRound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRoundJpaRepository extends JpaRepository<ProjectRound, Long> {

    Optional<ProjectRound> findByIdAndProjectId(Long roundId, Long projectId);

    List<ProjectRound> findByProjectIdOrderByRoundNoAsc(Long projectId);

    long countByProjectId(Long projectId);

    Optional<ProjectRound> findTopByProjectIdOrderByRoundNoDesc(Long projectId);

    @Query("""
            select r.projectId as projectId, count(r) as total
            from ProjectRound r
            where r.projectId in :projectIds
            group by r.projectId
            """)
    List<ProjectRoundCount> countByProjectIds(@Param("projectIds") Collection<Long> projectIds);

    interface ProjectRoundCount {

        Long getProjectId();

        Long getTotal();
    }
}
