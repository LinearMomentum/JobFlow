package com.jobflow.reverse.api.dto;

import java.util.List;

public record ReverseQuestionListResponse(List<ReverseQuestionResponse> items,
        boolean canGenerate, String generateBlockedReason, boolean canRewrite,
        String rewriteBlockedReason, Long previousRoundId, boolean previousReviewAvailable) {
}
