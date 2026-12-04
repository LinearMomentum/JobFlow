package com.jobflow.selfintro.api;

import java.time.Instant;
import java.util.List;

import com.jobflow.selfintro.api.dto.AttachmentResponse;
import com.jobflow.selfintro.api.dto.SelfIntroResponse;
import com.jobflow.selfintro.domain.ProjectAttachment;
import com.jobflow.selfintro.domain.ProjectSelfIntro;
import com.jobflow.selfintro.domain.SelfIntroStatus;

public final class SelfIntroApiMapper {

    private SelfIntroApiMapper() {
    }

    public static SelfIntroResponse toSelfIntro(long projectId, ProjectSelfIntro intro,
            Long draftTaskId, Instant fallbackUpdatedAt, List<ProjectAttachment> attachments) {
        List<AttachmentResponse> attachmentResponses = attachments == null
                ? List.of()
                : attachments.stream().map(item -> toAttachment(projectId, item)).toList();
        if (intro == null) {
            return new SelfIntroResponse(null, null, null, SelfIntroStatus.NONE, null, null,
                    attachmentResponses, fallbackUpdatedAt);
        }
        return new SelfIntroResponse(intro.getFinalContent(), intro.getPendingContent(),
                intro.getPendingSource(), intro.getDraftStatus(), intro.getPendingGeneratedAt(),
                draftTaskId, attachmentResponses, intro.getUpdatedAt());
    }

    public static AttachmentResponse toAttachment(long projectId, ProjectAttachment attachment) {
        String downloadUrl = "/api/v1/projects/" + projectId + "/attachments/"
                + attachment.getId() + "/download";
        return new AttachmentResponse(attachment.getId(), attachment.getOriginalName(),
                attachment.getContentType(), attachment.getFileSizeBytes(),
                attachment.getCreatedAt(), downloadUrl);
    }
}
