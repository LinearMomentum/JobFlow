package com.jobflow.project.api.dto;

import java.util.List;

public record ProjectOverviewResponse(ProjectResponse project, List<RoundResponse> rounds,
        SelfIntroSummaryResponse selfIntro, AiRecordSummaryResponse aiRecord) {
}
