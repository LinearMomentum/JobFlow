package com.jobflow.selfintro.api;

import com.jobflow.ai.api.AiApiMapper;
import com.jobflow.ai.api.dto.AiTaskResponse;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.common.web.ApiResponse;
import com.jobflow.selfintro.api.dto.DraftRequest;
import com.jobflow.selfintro.api.dto.SaveContentRequest;
import com.jobflow.selfintro.api.dto.SelfIntroResponse;
import com.jobflow.selfintro.application.SelfIntroService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/self-intro")
public class SelfIntroController {

    private final SelfIntroService selfIntroService;

    public SelfIntroController(SelfIntroService selfIntroService) {
        this.selfIntroService = selfIntroService;
    }

    @GetMapping
    public ApiResponse<SelfIntroResponse> get(@PathVariable long projectId) {
        return ApiResponse.ok(selfIntroService.get(projectId));
    }

    @PutMapping("/final")
    public ApiResponse<SelfIntroResponse> saveFinal(@PathVariable long projectId,
            @Valid @RequestBody SaveContentRequest request) {
        return ApiResponse.ok(selfIntroService.saveFinal(projectId, request.content()));
    }

    @PutMapping("/pending")
    public ApiResponse<SelfIntroResponse> savePending(@PathVariable long projectId,
            @Valid @RequestBody SaveContentRequest request) {
        return ApiResponse.ok(selfIntroService.savePending(projectId, request.content()));
    }

    @PostMapping("/initial-draft")
    public ResponseEntity<ApiResponse<AiTaskResponse>> requestInitialDraft(
            @PathVariable long projectId,
            @RequestBody(required = false) DraftRequest request) {
        boolean overwrite = request != null && request.overwrite();
        AiTask task = selfIntroService.requestInitialDraft(projectId, overwrite);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(AiApiMapper.toTask(task)));
    }

    @PostMapping("/rewrite")
    public ApiResponse<SelfIntroResponse> rewrite(@PathVariable long projectId,
            @RequestBody(required = false) DraftRequest request) {
        boolean overwrite = request != null && request.overwrite();
        return ApiResponse.ok(selfIntroService.rewrite(projectId, overwrite));
    }

    @PostMapping("/adopt")
    public ApiResponse<SelfIntroResponse> adopt(@PathVariable long projectId) {
        return ApiResponse.ok(selfIntroService.adoptPending(projectId));
    }

    @DeleteMapping("/pending")
    public ApiResponse<SelfIntroResponse> discard(@PathVariable long projectId) {
        return ApiResponse.ok(selfIntroService.discardPending(projectId));
    }
}
