package com.jobflow.project.domain;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 轮次仓储端口。
 */
public interface ProjectRoundRepository {

    ProjectRound save(ProjectRound round);

    Optional<ProjectRound> findByIdAndProjectId(long roundId, long projectId);

    Optional<ProjectRound> findById(long roundId);

    List<ProjectRound> findByProjectIdOrderByRoundNoAsc(long projectId);

    long countByProjectId(long projectId);

    Optional<ProjectRound> findTopByProjectIdOrderByRoundNoDesc(long projectId);

    void delete(ProjectRound round);

    /**
     * 批量统计项目轮次数，返回 projectId -> count。
     */
    Map<Long, Long> countByProjectIds(Collection<Long> projectIds);
}
