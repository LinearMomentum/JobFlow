package com.jobflow.project.application;

import java.util.List;
import java.util.Map;

import com.jobflow.common.query.RoundProgressQuery;
import com.jobflow.project.domain.ProjectRound;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 轮次进度解析：M4 实现 {@link RoundProgressQuery} 之前返回默认值。
 */
@Component
public class RoundProgressResolver {

    private final ObjectProvider<RoundProgressQuery> queryProvider;

    public RoundProgressResolver(ObjectProvider<RoundProgressQuery> queryProvider) {
        this.queryProvider = queryProvider;
    }

    public Map<Long, RoundProgressQuery.RoundProgress> load(List<ProjectRound> rounds) {
        if (rounds == null || rounds.isEmpty()) {
            return Map.of();
        }
        RoundProgressQuery query = queryProvider.getIfAvailable();
        if (query == null) {
            return Map.of();
        }
        List<Long> roundIds = rounds.stream().map(ProjectRound::getId).toList();
        Map<Long, RoundProgressQuery.RoundProgress> progress = query.findProgress(roundIds);
        return progress == null ? Map.of() : progress;
    }

    public RoundProgressQuery.RoundProgress resolve(
            Map<Long, RoundProgressQuery.RoundProgress> progress, ProjectRound round) {
        return progress.getOrDefault(round.getId(), RoundProgressQuery.RoundProgress.NONE);
    }
}
