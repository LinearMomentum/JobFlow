package com.jobflow.project.api.dto;

import java.time.Instant;
import java.time.LocalDate;

public record ProjectListItemResponse(Long id, String projectName, String projectType,
        String companyName, String companyAddress, String applicationPlatform,
        String jobTitle, String caseTitle, long roundCount,
        LocalDate nextInterviewDate, String nextInterviewTime, Instant updatedAt) {
}
