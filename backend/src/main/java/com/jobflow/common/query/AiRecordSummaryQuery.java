package com.jobflow.common.query;

import java.time.Instant;

/**
 * 跨模块只读端口：项目 AI 生成记录摘要。
 *
 * <p>由 M5 提供实现；在 M5 实现之前，M1 概览使用 {@link AiRecordSummary#empty()}。</p>
 */
public interface AiRecordSummaryQuery {

    AiRecordSummary findSummary(long projectId);

    record AiRecordSummary(Instant lastUpdatedAt, long count) {

        public static AiRecordSummary empty() {
            return new AiRecordSummary(null, 0);
        }
    }
}
