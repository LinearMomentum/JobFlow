package com.jobflow.project.api;

import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jobflow.common.web.ApiResponse;
import com.jobflow.common.web.PageResponse;
import com.jobflow.project.api.dto.CreateProjectRequest;
import com.jobflow.project.api.dto.CreateProjectResultResponse;
import com.jobflow.project.api.dto.IdResponse;
import com.jobflow.project.api.dto.ProjectListItemResponse;
import com.jobflow.project.api.dto.ProjectOverviewResponse;
import com.jobflow.project.api.dto.ProjectResponse;
import com.jobflow.project.application.CreateProjectResult;
import com.jobflow.project.application.ProjectCommand;
import com.jobflow.project.application.ProjectListEntry;
import com.jobflow.project.application.ProjectOverviewView;
import com.jobflow.project.application.ProjectPatch;
import com.jobflow.project.application.ProjectService;
import com.jobflow.project.application.ProjectView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    public ApiResponse<PageResponse<ProjectListItemResponse>> list(
            @RequestParam(required = false)
            @Size(max = 100, message = "关键词长度不能超过 100 个字符") String keyword,
            @RequestParam(required = false)
            @Pattern(regexp = "all|company_interview|case_interview",
                    message = "类型必须为 all / company_interview / case_interview") String type,
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "页码从 1 开始") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "每页条数至少为 1")
            @Max(value = 100, message = "每页条数最多为 100") int pageSize) {
        Page<ProjectListEntry> result = projectService.list(keyword, type, page, pageSize);
        List<ProjectListItemResponse> items = result.getContent().stream()
                .map(ProjectApiMapper::toListItem)
                .toList();
        return ApiResponse.ok(PageResponse.of(items, page, pageSize, result.getTotalElements()));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CreateProjectResultResponse>> create(
            @Valid @RequestBody CreateProjectRequest request) {
        ProjectCommand command = new ProjectCommand(
                request.projectType(),
                request.companyName(),
                request.applicationPlatform(),
                request.companyNature(),
                request.companyAddress(),
                request.companyScope(),
                request.jobTitle(),
                request.jobDescription(),
                request.caseTitle(),
                request.caseDescription());
        CreateProjectResult result = projectService.create(command);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(ProjectApiMapper.toCreateResult(result)));
    }

    @GetMapping("/{projectId}")
    public ApiResponse<ProjectResponse> get(@PathVariable long projectId) {
        ProjectView view = projectService.get(projectId);
        return ApiResponse.ok(ProjectApiMapper.toProject(view));
    }

    @PatchMapping("/{projectId}")
    public ApiResponse<ProjectResponse> update(@PathVariable long projectId,
            @RequestBody ObjectNode body) {
        ProjectPatch patch = ProjectApiMapper.parseProjectPatch(body);
        ProjectView view = projectService.update(projectId, patch);
        return ApiResponse.ok(ProjectApiMapper.toProject(view));
    }

    @DeleteMapping("/{projectId}")
    public ApiResponse<IdResponse> delete(@PathVariable long projectId) {
        return ApiResponse.ok(new IdResponse(projectService.delete(projectId)));
    }

    @GetMapping("/{projectId}/overview")
    public ApiResponse<ProjectOverviewResponse> overview(@PathVariable long projectId) {
        ProjectOverviewView view = projectService.overview(projectId);
        return ApiResponse.ok(ProjectApiMapper.toOverview(view));
    }
}
