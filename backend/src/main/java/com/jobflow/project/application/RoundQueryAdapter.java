package com.jobflow.project.application;

import java.util.List;
import java.util.Optional;

import com.jobflow.common.query.RoundQueryPort;
import com.jobflow.project.domain.ProjectRound;
import com.jobflow.project.domain.ProjectRoundRepository;
import org.springframework.stereotype.Component;

@Component
public class RoundQueryAdapter implements RoundQueryPort {

    private final ProjectRoundRepository roundRepository;

    public RoundQueryAdapter(ProjectRoundRepository roundRepository) {
        this.roundRepository = roundRepository;
    }

    @Override
    public List<RoundContext> findRounds(long projectId) {
        return roundRepository.findByProjectIdOrderByRoundNoAsc(projectId).stream()
                .map(this::toContext)
                .toList();
    }

    @Override
    public Optional<RoundContext> findRound(long projectId, long roundId) {
        return roundRepository.findByIdAndProjectId(roundId, projectId).map(this::toContext);
    }

    @Override
    public Optional<RoundContext> findRoundById(long roundId) {
        return roundRepository.findById(roundId).map(this::toContext);
    }

    private RoundContext toContext(ProjectRound round) {
        return new RoundContext(round.getId(), round.getProjectId(), round.getRoundNo(),
                round.getName(), round.getInterviewDate(), round.getPlannedDurationMinutes());
    }
}
