package com.jobflow.project.application;

import com.jobflow.project.domain.Project;

public record CreateProjectResult(Project project, long roundCount, Long selfIntroDraftTaskId) {
}
