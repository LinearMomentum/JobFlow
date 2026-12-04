package com.jobflow.ai.api;

import com.jobflow.ai.api.dto.AiConfigResponse;
import com.jobflow.ai.api.dto.AiConfigUpdateRequest;
import com.jobflow.ai.api.dto.ConnectionTestResponse;
import com.jobflow.ai.application.AiConfigService;
import com.jobflow.common.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/settings/ai")
public class AiConfigController {

    private final AiConfigService aiConfigService;

    public AiConfigController(AiConfigService aiConfigService) {
        this.aiConfigService = aiConfigService;
    }

    @GetMapping
    public ApiResponse<AiConfigResponse> get() {
        return ApiResponse.ok(AiApiMapper.toConfig(aiConfigService.getConfig()));
    }

    @PutMapping
    public ApiResponse<AiConfigResponse> update(@Valid @RequestBody AiConfigUpdateRequest request) {
        AiConfigService.AiConfigUpdateCommand command = new AiConfigService.AiConfigUpdateCommand(
                request.endpoint(), request.apiKey(), request.model(), request.enabled(),
                request.clearApiKey());
        return ApiResponse.ok(AiApiMapper.toConfig(aiConfigService.update(command)));
    }

    @PostMapping("/test")
    public ApiResponse<ConnectionTestResponse> testConnection() {
        return ApiResponse.ok(AiApiMapper.toTestResult(aiConfigService.testConnection()));
    }
}
