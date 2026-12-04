package com.jobflow.qualification.api.dto;

import java.time.Instant;
import java.time.LocalDate;

public record QualificationResponse(Long id, String name, LocalDate acquiredDate, String score,
        Instant createdAt, Instant updatedAt) {
}
