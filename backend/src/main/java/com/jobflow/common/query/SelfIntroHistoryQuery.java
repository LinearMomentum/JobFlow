package com.jobflow.common.query;

import java.time.Instant;
import java.util.List;

/**
 * 跨模块只读端口：历史最终版自我介绍。由 M2 实现，供 S3 组装上下文。
 */
public interface SelfIntroHistoryQuery {

    List<SelfIntroHistoryItem> findRecentExcludingProject(long excludeProjectId, int limit);

    record SelfIntroHistoryItem(long projectId, String projectName, String finalContent,
            Instant updatedAt) {
    }
}
