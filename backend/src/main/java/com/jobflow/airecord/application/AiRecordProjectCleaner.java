package com.jobflow.airecord.application;

import com.jobflow.common.query.ProjectScopedDataCleaner;
import org.springframework.stereotype.Component;

@Component
public class AiRecordProjectCleaner implements ProjectScopedDataCleaner {

    private final AiRecordService aiRecordService;

    public AiRecordProjectCleaner(AiRecordService aiRecordService) {
        this.aiRecordService = aiRecordService;
    }

    @Override
    public void deleteByProjectId(long projectId) {
        aiRecordService.deleteByProjectId(projectId);
    }
}
