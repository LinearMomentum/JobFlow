package com.jobflow.questionbank.api.dto;

import java.time.Instant;
import java.util.List;

public record QuestionDetailResponse(Long id, String examCode, String sourceSection,
        String sourceYear, String sourceQuestionNo, String category, PassageResponse passage,
        String questionText, String optionA, String optionB, String optionC, String optionD,
        List<String> options, String answer, String explanation, String aiExplanation,
        List<String> imageUrls, Instant createdAt, Instant updatedAt) {
}
