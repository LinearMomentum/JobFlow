package com.jobflow.project.api.dto;

import java.time.Instant;
import java.time.LocalDate;

public record RoundResponse(Long id, Long projectId, int roundNo, String name,
        LocalDate interviewDate, String interviewTime, String interviewUrl,
        int plannedDurationMinutes, String status, int qaCount,
        boolean hasReview, Instant createdAt, Instant updatedAt) {
}
