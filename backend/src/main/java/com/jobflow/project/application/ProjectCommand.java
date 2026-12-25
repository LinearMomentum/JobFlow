package com.jobflow.project.application;

public record ProjectCommand(String projectType, String companyName, String applicationPlatform, String companyNature,
        String companyAddress, String companyScope, String jobTitle, String jobDescription,
        String caseTitle, String caseDescription) {
}
