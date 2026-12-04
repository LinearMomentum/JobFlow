package com.jobflow.project.application;

import com.jobflow.project.domain.Project;

public record ProjectView(Project project, long roundCount) {
}
