package com.jobflow.questionbank.api.dto;

import java.util.List;

public record PracticeStatsResponse(List<ExamPracticeStatResponse> exams,
        List<CategoryPracticeStatResponse> categories) {
}
