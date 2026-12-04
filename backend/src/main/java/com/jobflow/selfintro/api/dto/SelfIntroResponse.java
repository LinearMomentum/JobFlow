package com.jobflow.selfintro.api.dto;

import java.time.Instant;
import java.util.List;

public record SelfIntroResponse(String finalContent, String pendingContent, String pendingSource,
        String draftStatus, Instant pendingGeneratedAt, Long draftTaskId,
        List<AttachmentResponse> attachments, Instant updatedAt) {
}
