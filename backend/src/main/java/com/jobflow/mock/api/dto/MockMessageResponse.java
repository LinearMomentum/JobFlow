package com.jobflow.mock.api.dto;

import java.time.Instant;

public record MockMessageResponse(Long id, String messageType, String content,
        String translatedText, int sortOrder, Instant createdAt, Instant updatedAt) {
}
