package com.jobflow.common.query;

import java.time.Instant;
import java.util.List;

/**
 * 跨模块只读端口：历史 AI 生成记录。由 M5 实现，供 S3 组装上下文。
 */
public interface AiRecordHistoryQuery {

    List<AiRecordHistoryItem> findRecentExcludingProject(long excludeProjectId, int limit);

    List<AiRecordHistoryItem> findRecentByProject(long projectId, int limit);

    record AiRecordHistoryItem(String sceneType, String triggerText, String resultText,
            Instant createdAt) {
    }
}
