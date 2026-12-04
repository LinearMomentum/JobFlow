package com.jobflow.airecord.application;

import java.util.List;

import com.jobflow.airecord.domain.ProjectAiRecord;
import com.jobflow.common.query.AiRecordAppendPort;
import com.jobflow.common.query.AiRecordHistoryQuery;
import com.jobflow.common.query.AiRecordSummaryQuery;
import org.springframework.stereotype.Component;

@Component
public class AiRecordPortsAdapter implements AiRecordAppendPort, AiRecordHistoryQuery,
        AiRecordSummaryQuery {

    private final AiRecordService aiRecordService;

    public AiRecordPortsAdapter(AiRecordService aiRecordService) {
        this.aiRecordService = aiRecordService;
    }

    @Override
    public void append(long projectId, String sceneType, String triggerText, String resultText) {
        aiRecordService.append(projectId, sceneType, triggerText, resultText);
    }

    @Override
    public List<AiRecordHistoryItem> findRecentExcludingProject(long excludeProjectId, int limit) {
        return aiRecordService.recentExcludingProject(excludeProjectId, limit).stream()
                .map(this::toHistoryItem)
                .toList();
    }

    @Override
    public List<AiRecordHistoryItem> findRecentByProject(long projectId, int limit) {
        return aiRecordService.recentByProject(projectId, limit).stream()
                .map(this::toHistoryItem)
                .toList();
    }

    @Override
    public AiRecordSummary findSummary(long projectId) {
        AiRecordService.Summary summary = aiRecordService.summary(projectId);
        return new AiRecordSummary(summary.lastUpdatedAt(), summary.count());
    }

    private AiRecordHistoryItem toHistoryItem(ProjectAiRecord record) {
        return new AiRecordHistoryItem(record.getSceneType(), record.getTriggerText(),
                record.getResultText(), record.getCreatedAt());
    }
}
