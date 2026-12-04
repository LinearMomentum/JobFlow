package com.jobflow.selfintro.api.dto;

import java.time.Instant;

public record AttachmentResponse(Long id, String originalName, String contentType,
        long fileSizeBytes, Instant createdAt, String downloadUrl) {
}
