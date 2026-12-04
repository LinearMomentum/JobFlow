package com.jobflow.common.query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 跨模块只读端口：项目轮次上下文。由 M1 实现。
 */
public interface RoundQueryPort {

    List<RoundContext> findRounds(long projectId);

    Optional<RoundContext> findRound(long projectId, long roundId);

    Optional<RoundContext> findRoundById(long roundId);

    record RoundContext(long id, long projectId, int roundNo, String name, LocalDate interviewDate,
            int plannedDurationMinutes) {
    }
}
