package com.jobflow.project.application;

import com.jobflow.project.domain.ProjectRound;

public record RoundView(ProjectRound round, int qaCount, boolean hasReview) {

    public String status() {
        if (hasReview) {
            return "reviewed";
        }
        if (qaCount > 0) {
            return "recorded";
        }
        return "not_recorded";
    }
}
