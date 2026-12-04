package com.jobflow.project.infrastructure;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.jobflow.project.domain.ProjectRound;
import com.jobflow.project.domain.ProjectRoundRepository;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectRoundRepositoryAdapter implements ProjectRoundRepository {

    private final ProjectRoundJpaRepository jpaRepository;

    public ProjectRoundRepositoryAdapter(ProjectRoundJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public ProjectRound save(ProjectRound round) {
        return jpaRepository.save(round);
    }

    @Override
    public Optional<ProjectRound> findByIdAndProjectId(long roundId, long projectId) {
        return jpaRepository.findByIdAndProjectId(roundId, projectId);
    }

    @Override
    public Optional<ProjectRound> findById(long roundId) {
        return jpaRepository.findById(roundId);
    }

    @Override
    public List<ProjectRound> findByProjectIdOrderByRoundNoAsc(long projectId) {
        return jpaRepository.findByProjectIdOrderByRoundNoAsc(projectId);
    }

    @Override
    public long countByProjectId(long projectId) {
        return jpaRepository.countByProjectId(projectId);
    }

    @Override
    public Optional<ProjectRound> findTopByProjectIdOrderByRoundNoDesc(long projectId) {
        return jpaRepository.findTopByProjectIdOrderByRoundNoDesc(projectId);
    }

    @Override
    public void delete(ProjectRound round) {
        jpaRepository.delete(round);
    }

    @Override
    public Map<Long, Long> countByProjectIds(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (ProjectRoundJpaRepository.ProjectRoundCount row : jpaRepository.countByProjectIds(projectIds)) {
            counts.put(row.getProjectId(), row.getTotal());
        }
        return counts;
    }
}
