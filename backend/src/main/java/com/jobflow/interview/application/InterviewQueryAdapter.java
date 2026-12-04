package com.jobflow.interview.application;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.jobflow.common.query.InterviewReviewHistoryQuery;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.common.query.RoundProgressQuery;
import com.jobflow.common.query.RoundQueryPort;
import com.jobflow.common.query.RoundReviewQuery;
import com.jobflow.interview.infrastructure.QaItemJpaRepository;
import com.jobflow.interview.infrastructure.RoundReviewJpaRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
public class InterviewQueryAdapter implements RoundReviewQuery, RoundProgressQuery,
        InterviewReviewHistoryQuery {

    private final QaItemJpaRepository qaItemRepository;
    private final RoundReviewJpaRepository reviewRepository;
    private final RoundQueryPort roundQueryPort;
    private final ProjectQueryPort projectQueryPort;

    public InterviewQueryAdapter(QaItemJpaRepository qaItemRepository,
            RoundReviewJpaRepository reviewRepository, RoundQueryPort roundQueryPort,
            ProjectQueryPort projectQueryPort) {
        this.qaItemRepository = qaItemRepository;
        this.reviewRepository = reviewRepository;
        this.roundQueryPort = roundQueryPort;
        this.projectQueryPort = projectQueryPort;
    }

    @Override
    public Optional<RoundReviewQuery.RoundReview> findByRoundId(long roundId) {
        return reviewRepository.findByRoundId(roundId)
                .map(review -> new RoundReviewQuery.RoundReview(review.getRoundId(),
                        review.getContent(), review.getUpdatedAt()));
    }

    @Override
    public Map<Long, RoundProgress> findProgress(Collection<Long> roundIds) {
        Map<Long, RoundProgress> progress = new HashMap<>();
        if (roundIds == null || roundIds.isEmpty()) {
            return progress;
        }
        for (Long roundId : roundIds) {
            progress.put(roundId, RoundProgress.NONE);
        }
        for (QaItemJpaRepository.RoundQaCount row : qaItemRepository.countByRoundIds(roundIds)) {
            RoundProgress current = progress.getOrDefault(row.getRoundId(), RoundProgress.NONE);
            progress.put(row.getRoundId(),
                    new RoundProgress(row.getTotal().intValue(), current.hasReview()));
        }
        Set<Long> reviewedRoundIds = reviewRepository.findByRoundIdIn(roundIds).stream()
                .map(com.jobflow.interview.domain.RoundReview::getRoundId)
                .collect(Collectors.toSet());
        for (Long roundId : reviewedRoundIds) {
            RoundProgress current = progress.getOrDefault(roundId, RoundProgress.NONE);
            progress.put(roundId, new RoundProgress(current.qaCount(), true));
        }
        return progress;
    }

    @Override
    public List<ReviewHistoryItem> findRecentExcludingProject(long excludeProjectId, int limit) {
        int fetchSize = Math.max(limit * 3, 10);
        List<com.jobflow.interview.domain.RoundReview> reviews =
                reviewRepository.findRecent(PageRequest.of(0, fetchSize));
        List<ReviewHistoryItem> items = new ArrayList<>();
        for (com.jobflow.interview.domain.RoundReview review : reviews) {
            if (items.size() >= limit) {
                break;
            }
            Optional<RoundQueryPort.RoundContext> round =
                    roundQueryPort.findRoundById(review.getRoundId());
            if (round.isEmpty() || round.get().projectId() == excludeProjectId) {
                continue;
            }
            String projectName = projectQueryPort.findContext(round.get().projectId())
                    .map(ProjectQueryPort.ProjectContext::projectName)
                    .orElse("项目 " + round.get().projectId());
            items.add(new ReviewHistoryItem(round.get().projectId(), projectName,
                    round.get().roundNo(), review.getContent(), review.getUpdatedAt()));
        }
        return items;
    }

    @Override
    public List<ReviewHistoryItem> findRecentAll(int limit) {
        int fetchSize = Math.max(limit * 3, 10);
        List<com.jobflow.interview.domain.RoundReview> reviews =
                reviewRepository.findRecent(PageRequest.of(0, fetchSize));
        List<ReviewHistoryItem> items = new ArrayList<>();
        for (com.jobflow.interview.domain.RoundReview review : reviews) {
            if (items.size() >= limit) {
                break;
            }
            Optional<RoundQueryPort.RoundContext> round =
                    roundQueryPort.findRoundById(review.getRoundId());
            if (round.isEmpty()) {
                continue;
            }
            String projectName = projectQueryPort.findContext(round.get().projectId())
                    .map(ProjectQueryPort.ProjectContext::projectName)
                    .orElse("项目 " + round.get().projectId());
            items.add(new ReviewHistoryItem(round.get().projectId(), projectName,
                    round.get().roundNo(), review.getContent(), review.getUpdatedAt()));
        }
        return items;
    }
}
