package com.jobflow.common.query;

import java.time.Instant;
import java.util.List;

/**
 * 跨模块只读端口：历史已保存复盘。由 M4 实现；未实现时 S3 视为空。
 */
public interface InterviewReviewHistoryQuery {

    List<ReviewHistoryItem> findRecentExcludingProject(long excludeProjectId, int limit);

    /**
     * 全部项目最近保存的复盘；供 M6 模拟面试使用。
     */
    List<ReviewHistoryItem> findRecentAll(int limit);

    record ReviewHistoryItem(long projectId, String projectName, int roundNo, String content,
            Instant updatedAt) {
    }
}
