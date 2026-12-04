package com.jobflow.project.application;

import java.time.LocalDate;

public record RoundCommand(String name, LocalDate interviewDate, Integer plannedDurationMinutes) {
}
