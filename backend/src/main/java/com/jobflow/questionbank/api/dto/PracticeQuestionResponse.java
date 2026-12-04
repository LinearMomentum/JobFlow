package com.jobflow.questionbank.api.dto;

import java.time.Instant;
import java.util.List;

public record PracticeQuestionResponse(Long id, String examCode, String category,
        PassageResponse passage, String questionText, String optionA, String optionB,
        String optionC, String optionD, List<String> options, List<String> imageUrls,
        Instant updatedAt) {
}
