package com.jobflow.common.query;

import java.time.Instant;

/**
 * 跨模块只读端口：项目自我介绍状态摘要。
 *
 * <p>由 M2 提供实现；在 M2 实现之前，M1 概览使用 {@link SelfIntroSummary#none()}。</p>
 */
public interface SelfIntroSummaryQuery {

    SelfIntroSummary findSummary(long projectId);

    record SelfIntroSummary(String draftStatus, boolean hasFinal, boolean hasPending,
            Instant pendingGeneratedAt, Long draftTaskId) {

        public static SelfIntroSummary none() {
            return new SelfIntroSummary("none", false, false, null, null);
        }
    }
}
