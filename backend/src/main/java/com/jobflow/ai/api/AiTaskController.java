package com.jobflow.ai.api;

import com.jobflow.ai.api.dto.AiTaskResponse;
import com.jobflow.ai.application.AiTaskService;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.common.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ai-tasks")
public class AiTaskController {

    private final AiTaskService aiTaskService;

    public AiTaskController(AiTaskService aiTaskService) {
        this.aiTaskService = aiTaskService;
    }

    @GetMapping("/{taskId}")
    public ApiResponse<AiTaskResponse> get(@PathVariable long taskId) {
        return ApiResponse.ok(AiApiMapper.toTask(aiTaskService.getTask(taskId)));
    }

    @PostMapping("/{taskId}/retry")
    public ResponseEntity<ApiResponse<AiTaskResponse>> retry(@PathVariable long taskId) {
        AiTask task = aiTaskService.retry(taskId);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(AiApiMapper.toTask(task)));
    }
}
