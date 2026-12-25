package com.jobflow.project.application;

import java.time.LocalDate;

import com.jobflow.project.domain.Project;

public record ProjectListEntry(Project project, long roundCount, LocalDate nextInterviewDate, String nextInterviewTime) {
}
