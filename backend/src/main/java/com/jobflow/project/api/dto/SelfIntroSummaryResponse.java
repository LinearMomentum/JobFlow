package com.jobflow.project.api.dto;

import java.time.Instant;

public record SelfIntroSummaryResponse(String draftStatus, boolean hasFinal, boolean hasPending,
        Instant pendingGeneratedAt, Long draftTaskId) {
}
