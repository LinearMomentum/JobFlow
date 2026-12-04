package com.jobflow.project.application;

import java.util.List;

import com.jobflow.common.query.AiRecordSummaryQuery;
import com.jobflow.common.query.SelfIntroSummaryQuery;
import com.jobflow.project.domain.Project;

public record ProjectOverviewView(Project project, long roundCount, List<RoundView> rounds,
        SelfIntroSummaryQuery.SelfIntroSummary selfIntro,
        AiRecordSummaryQuery.AiRecordSummary aiRecord) {

    public ProjectOverviewView {
        rounds = rounds == null ? List.of() : List.copyOf(rounds);
    }
}
