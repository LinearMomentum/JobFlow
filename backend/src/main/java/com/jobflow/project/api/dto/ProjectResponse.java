package com.jobflow.project.api.dto;

import java.time.Instant;

public record ProjectResponse(Long id, String projectType, String companyName, String applicationPlatform, String companyNature,
        String companyAddress, String companyScope, String jobTitle, String jobDescription,
        String caseTitle, String caseDescription, String projectName, long roundCount,
        Instant createdAt, Instant updatedAt) {
}
