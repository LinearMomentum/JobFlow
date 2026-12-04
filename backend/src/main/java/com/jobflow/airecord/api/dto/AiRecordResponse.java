package com.jobflow.airecord.api.dto;

import java.time.Instant;

public record AiRecordResponse(Long id, String sceneType, String triggerText, String resultText,
        Instant createdAt) {
}
