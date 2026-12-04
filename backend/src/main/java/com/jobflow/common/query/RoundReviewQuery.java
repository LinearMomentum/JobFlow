package com.jobflow.common.query;

import java.time.Instant;
import java.util.Optional;

/**
 * 跨模块只读端口：轮次复盘。由 M4 实现；未实现时视为不存在。
 */
public interface RoundReviewQuery {

    Optional<RoundReview> findByRoundId(long roundId);

    record RoundReview(long roundId, String content, Instant updatedAt) {
    }
}
