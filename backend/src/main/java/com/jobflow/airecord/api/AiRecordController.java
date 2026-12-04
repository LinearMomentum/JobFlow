package com.jobflow.airecord.api;

import java.util.List;

import com.jobflow.airecord.api.dto.AiRecordResponse;
import com.jobflow.airecord.application.AiRecordService;
import com.jobflow.airecord.domain.ProjectAiRecord;
import com.jobflow.common.web.ApiResponse;
import com.jobflow.common.web.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/projects/{projectId}/ai-records")
public class AiRecordController {

    private final AiRecordService aiRecordService;

    public AiRecordController(AiRecordService aiRecordService) {
        this.aiRecordService = aiRecordService;
    }

    @GetMapping
    public ApiResponse<PageResponse<AiRecordResponse>> list(@PathVariable long projectId,
            @RequestParam(required = false) String sceneType,
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "页码从 1 开始") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "每页条数至少为 1")
            @Max(value = 100, message = "每页条数最多为 100") int pageSize) {
        Page<ProjectAiRecord> result = aiRecordService.list(projectId, sceneType, page, pageSize);
        List<AiRecordResponse> items = result.getContent().stream()
                .map(record -> new AiRecordResponse(record.getId(), record.getSceneType(),
                        record.getTriggerText(), record.getResultText(), record.getCreatedAt()))
                .toList();
        return ApiResponse.ok(PageResponse.of(items, page, pageSize, result.getTotalElements()));
    }
}
