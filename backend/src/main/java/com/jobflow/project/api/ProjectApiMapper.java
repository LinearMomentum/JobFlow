package com.jobflow.project.api;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.web.FieldErrorDetail;
import com.jobflow.project.api.dto.AiRecordSummaryResponse;
import com.jobflow.project.api.dto.CreateProjectResultResponse;
import com.jobflow.project.api.dto.ProjectListItemResponse;
import com.jobflow.project.api.dto.ProjectOverviewResponse;
import com.jobflow.project.api.dto.ProjectResponse;
import com.jobflow.project.api.dto.RoundResponse;
import com.jobflow.project.api.dto.SelfIntroSummaryResponse;
import com.jobflow.project.application.CreateProjectResult;
import com.jobflow.project.application.ProjectListEntry;
import com.jobflow.project.application.ProjectOverviewView;
import com.jobflow.project.application.ProjectPatch;
import com.jobflow.project.application.ProjectView;
import com.jobflow.project.application.RoundPatch;
import com.jobflow.project.application.RoundView;
import com.jobflow.project.domain.Project;
import com.jobflow.project.domain.ProjectRound;

public final class ProjectApiMapper {

    private static final Set<String> PROJECT_PATCH_FIELDS = Set.of(
            "projectType", "companyName", "applicationPlatform", "companyNature", "companyAddress", "companyScope",
            "jobTitle", "jobDescription", "caseTitle", "caseDescription");

    private ProjectApiMapper() {
    }

    public static ProjectListItemResponse toListItem(ProjectListEntry entry) {
        Project project = entry.project();
        return new ProjectListItemResponse(
                project.getId(),
                project.projectName(),
                project.getProjectType(),
                project.getCompanyName(),
                project.getCompanyAddress(),
                project.getApplicationPlatform(),
                project.getJobTitle(),
                project.getCaseTitle(),
                entry.roundCount(),
                entry.nextInterviewDate(),
                entry.nextInterviewTime(),
                project.getUpdatedAt());
    }

    public static ProjectResponse toProject(ProjectView view) {
        return toProject(view.project(), view.roundCount());
    }

    public static ProjectResponse toProject(Project project, long roundCount) {
        return new ProjectResponse(
                project.getId(),
                project.getProjectType(),
                project.getCompanyName(),
                project.getApplicationPlatform(),
                project.getCompanyNature(),
                project.getCompanyAddress(),
                project.getCompanyScope(),
                project.getJobTitle(),
                project.getJobDescription(),
                project.getCaseTitle(),
                project.getCaseDescription(),
                project.projectName(),
                roundCount,
                project.getCreatedAt(),
                project.getUpdatedAt());
    }

    public static RoundResponse toRound(RoundView view) {
        ProjectRound round = view.round();
        return new RoundResponse(
                round.getId(),
                round.getProjectId(),
                round.getRoundNo(),
                round.getName(),
                round.getInterviewDate(),
                round.getInterviewTime() == null ? null : round.getInterviewTime().toString(),
                round.getInterviewUrl(),
                round.getPlannedDurationMinutes(),
                view.status(),
                view.qaCount(),
                view.hasReview(),
                round.getCreatedAt(),
                round.getUpdatedAt());
    }

    public static CreateProjectResultResponse toCreateResult(CreateProjectResult result) {
        return new CreateProjectResultResponse(
                toProject(result.project(), result.roundCount()),
                result.selfIntroDraftTaskId());
    }

    public static ProjectOverviewResponse toOverview(ProjectOverviewView view) {
        List<RoundResponse> rounds = view.rounds().stream()
                .map(ProjectApiMapper::toRound)
                .toList();
        SelfIntroSummaryResponse selfIntro = new SelfIntroSummaryResponse(
                view.selfIntro().draftStatus(),
                view.selfIntro().hasFinal(),
                view.selfIntro().hasPending(),
                view.selfIntro().pendingGeneratedAt(),
                view.selfIntro().draftTaskId());
        AiRecordSummaryResponse aiRecord = new AiRecordSummaryResponse(
                view.aiRecord().lastUpdatedAt(),
                view.aiRecord().count());
        return new ProjectOverviewResponse(
                toProject(view.project(), view.roundCount()),
                rounds,
                selfIntro,
                aiRecord);
    }

    public static ProjectPatch parseProjectPatch(ObjectNode body) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (String field : PROJECT_PATCH_FIELDS) {
            if (!body.has(field)) {
                continue;
            }
            JsonNode node = body.get(field);
            if (node.isNull()) {
                fields.put(field, null);
            } else if (node.isTextual()) {
                fields.put(field, node.asText());
            } else {
                throw validationError(field, "必须为字符串或 null");
            }
        }
        return new ProjectPatch(fields);
    }

    public static RoundPatch parseRoundPatch(ObjectNode body) {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (body.has("name")) {
            JsonNode node = body.get("name");
            if (node.isNull()) {
                fields.put("name", null);
            } else if (node.isTextual()) {
                fields.put("name", node.asText());
            } else {
                throw validationError("name", "必须为字符串或 null");
            }
        }
        if (body.has("interviewDate")) {
            JsonNode node = body.get("interviewDate");
            if (node.isNull()) {
                fields.put("interviewDate", null);
            } else if (node.isTextual()) {
                try {
                    fields.put("interviewDate", LocalDate.parse(node.asText()));
                } catch (DateTimeParseException ex) {
                    throw validationError("interviewDate", "格式必须为 YYYY-MM-DD");
                }
            } else {
                throw validationError("interviewDate", "格式必须为 YYYY-MM-DD");
            }
        }
        if (body.has("interviewUrl")) {
            JsonNode node = body.get("interviewUrl");
            if (!node.isNull() && !node.isTextual()) {
                throw validationError("interviewUrl", "必须为字符串或 null");
            }
            fields.put("interviewUrl", parseInterviewUrl(node.textValue()));
        }
        if (body.has("interviewTime")) {
            JsonNode node = body.get("interviewTime");
            fields.put("interviewTime", node.isNull() ? null : parseTime(node.asText()));
        }
        if (body.has("plannedDurationMinutes")) {
            JsonNode node = body.get("plannedDurationMinutes");
            if (node.isNull()) {
                fields.put("plannedDurationMinutes", null);
            } else if (node.isIntegralNumber()) {
                fields.put("plannedDurationMinutes", node.intValue());
            } else {
                throw validationError("plannedDurationMinutes", "必须为整数分钟");
            }
        }
        return new RoundPatch(fields);
    }

    static String parseInterviewUrl(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String url = value.strip();
        if (url.length() > 2048) {
            throw validationError("interviewUrl", "面试链接不能超过 2048 个字符");
        }
        try {
            URI uri = URI.create(url);
            if (("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null && uri.getPort() <= 65535) {
                return url;
            }
        } catch (IllegalArgumentException ignored) {
            // Avoid exposing the meeting URL in error details.
        }
        throw validationError("interviewUrl", "请输入有效的 HTTP 或 HTTPS 面试链接");
    }

    static LocalTime parseTime(String value) {
        if (value == null) {
            return null;
        }
        if (!value.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) {
            throw validationError("interviewTime", "格式必须为 HH:mm");
        }
        return LocalTime.parse(value);
    }

    private static BusinessException validationError(String field, String reason) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR,
                ErrorCode.VALIDATION_ERROR.defaultMessage(),
                List.of(new FieldErrorDetail(field, reason)));
    }
}
