package com.jobflow.mock.api;

import java.util.List;

import com.jobflow.common.web.ApiResponse;
import com.jobflow.common.web.PageResponse;
import com.jobflow.mock.api.dto.EndMockSessionResponse;
import com.jobflow.mock.api.dto.MockMessageResponse;
import com.jobflow.mock.api.dto.MockSessionDetailResponse;
import com.jobflow.mock.api.dto.MockSessionSummaryResponse;
import com.jobflow.mock.api.dto.MockTextResponse;
import com.jobflow.mock.api.dto.SaveMockAnswerRequest;
import com.jobflow.mock.api.dto.UpdateMockTextRequest;
import com.jobflow.mock.api.dto.UpdateMockTranslationRequest;
import com.jobflow.mock.application.MockSessionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/mock-sessions")
public class MockSessionController {

    private final MockSessionService mockSessionService;

    public MockSessionController(MockSessionService mockSessionService) {
        this.mockSessionService = mockSessionService;
    }

    @GetMapping
    public ApiResponse<PageResponse<MockSessionSummaryResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "页码从 1 开始") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "每页条数至少为 1")
            @Max(value = 100, message = "每页条数最多为 100") int pageSize) {
        return ApiResponse.ok(mockSessionService.list(status, page, pageSize));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<MockSessionSummaryResponse>> create() {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(mockSessionService.create()));
    }

    @GetMapping("/{sessionId}")
    public ApiResponse<MockSessionDetailResponse> get(@PathVariable long sessionId) {
        return ApiResponse.ok(mockSessionService.get(sessionId));
    }

    @PostMapping("/{sessionId}/answers")
    public ResponseEntity<ApiResponse<MockMessageResponse>> saveAnswer(
            @PathVariable long sessionId, @Valid @RequestBody SaveMockAnswerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(mockSessionService.saveAnswer(sessionId,
                        request.answerText())));
    }

    @PostMapping("/{sessionId}/questions")
    public ApiResponse<MockMessageResponse> generateQuestion(@PathVariable long sessionId) {
        return ApiResponse.ok(mockSessionService.generateQuestion(sessionId));
    }

    @PostMapping("/{sessionId}/end")
    public ResponseEntity<ApiResponse<EndMockSessionResponse>> end(@PathVariable long sessionId) {
        EndMockSessionResponse result = mockSessionService.end(sessionId);
        HttpStatus status = result.noticeCode() == null ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(ApiResponse.ok(result));
    }

    @PutMapping("/{sessionId}/feedback")
    public ApiResponse<MockTextResponse> updateFeedback(@PathVariable long sessionId,
            @Valid @RequestBody UpdateMockTextRequest request) {
        return ApiResponse.ok(mockSessionService.updateFeedback(sessionId, request.content()));
    }

    @PutMapping("/{sessionId}/report")
    public ApiResponse<MockTextResponse> updateReport(@PathVariable long sessionId,
            @Valid @RequestBody UpdateMockTextRequest request) {
        return ApiResponse.ok(mockSessionService.updateReport(sessionId, request.content()));
    }

    @PostMapping("/{sessionId}/translations")
    public ApiResponse<List<MockMessageResponse>> translate(@PathVariable long sessionId) {
        return ApiResponse.ok(mockSessionService.translate(sessionId));
    }

    @PutMapping("/{sessionId}/messages/{messageId}/translation")
    public ApiResponse<MockMessageResponse> updateMessageTranslation(
            @PathVariable long sessionId, @PathVariable long messageId,
            @Valid @RequestBody UpdateMockTranslationRequest request) {
        return ApiResponse.ok(mockSessionService.updateMessageTranslation(sessionId, messageId,
                request.translatedText()));
    }
}
