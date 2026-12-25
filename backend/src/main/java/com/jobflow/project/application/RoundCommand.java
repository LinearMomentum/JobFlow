package com.jobflow.project.application;

import java.time.LocalDate;
import java.time.LocalTime;

public record RoundCommand(String name, LocalDate interviewDate, LocalTime interviewTime,
       String interviewUrl, Integer plannedDurationMinutes) {
}
