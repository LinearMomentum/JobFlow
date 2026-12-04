package com.jobflow.questionbank.api;

import com.jobflow.common.web.ApiResponse;
import com.jobflow.common.web.PageResponse;
import com.jobflow.questionbank.api.dto.CheckResultResponse;
import com.jobflow.questionbank.api.dto.PracticeSessionDetailResponse;
import com.jobflow.questionbank.api.dto.PracticeSessionSummaryResponse;
import com.jobflow.questionbank.api.dto.StartPracticeSessionRequest;
import com.jobflow.questionbank.api.dto.StartPracticeSessionResponse;
import com.jobflow.questionbank.api.dto.SubmitPracticeAnswerRequest;
import com.jobflow.questionbank.application.PracticeSessionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/practice-sessions")
public class PracticeSessionController {

    private final PracticeSessionService practiceSessionService;

    public PracticeSessionController(PracticeSessionService practiceSessionService) {
        this.practiceSessionService = practiceSessionService;
    }

    @PostMapping
    public ApiResponse<StartPracticeSessionResponse> start(
            @Valid @RequestBody StartPracticeSessionRequest request) {
        return ApiResponse.ok(practiceSessionService.start(request));
    }

    @PostMapping("/{sessionId}/answers")
    public ApiResponse<CheckResultResponse> submitAnswer(@PathVariable long sessionId,
            @Valid @RequestBody SubmitPracticeAnswerRequest request) {
        return ApiResponse.ok(practiceSessionService.submitAnswer(sessionId, request));
    }

    @PostMapping("/{sessionId}/end")
    public ApiResponse<PracticeSessionSummaryResponse> end(@PathVariable long sessionId) {
        return ApiResponse.ok(practiceSessionService.end(sessionId));
    }

    @GetMapping
    public ApiResponse<PageResponse<PracticeSessionSummaryResponse>> list(
            @RequestParam(required = false) String examCode,
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "page 至少为 1") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "pageSize 至少为 1")
            @Max(value = 100, message = "pageSize 最多为 100") int pageSize) {
        return ApiResponse.ok(practiceSessionService.list(examCode, page, pageSize));
    }

    @GetMapping("/{sessionId}")
    public ApiResponse<PracticeSessionDetailResponse> detail(@PathVariable long sessionId) {
        return ApiResponse.ok(practiceSessionService.detail(sessionId));
    }
}
