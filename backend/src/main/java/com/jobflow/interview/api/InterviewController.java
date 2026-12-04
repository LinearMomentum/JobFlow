package com.jobflow.interview.api;

import java.util.List;

import com.jobflow.common.web.ApiResponse;
import com.jobflow.interview.api.dto.QaItemIdResponse;
import com.jobflow.interview.api.dto.QaItemRequest;
import com.jobflow.interview.api.dto.QaItemResponse;
import com.jobflow.interview.api.dto.QaTranslationRequest;
import com.jobflow.interview.api.dto.ReviewResponse;
import com.jobflow.interview.api.dto.SaveReviewRequest;
import com.jobflow.interview.application.InterviewService;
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
@RequestMapping("/api/v1/projects/{projectId}/rounds/{roundId}")
public class InterviewController {

    private final InterviewService interviewService;

    public InterviewController(InterviewService interviewService) {
        this.interviewService = interviewService;
    }

    @GetMapping("/qa-items")
    public ApiResponse<List<QaItemResponse>> listQa(@PathVariable long projectId,
            @PathVariable long roundId) {
        return ApiResponse.ok(interviewService.listQa(projectId, roundId));
    }

    @PostMapping("/qa-items")
    public ResponseEntity<ApiResponse<QaItemResponse>> createQa(@PathVariable long projectId,
            @PathVariable long roundId, @Valid @RequestBody QaItemRequest request) {
        QaItemResponse response = interviewService.createQa(projectId, roundId,
                request.questionText(), request.answerText(), request.sortOrder());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
    }

    @PutMapping("/qa-items/{qaItemId}")
    public ApiResponse<QaItemResponse> updateQa(@PathVariable long projectId,
            @PathVariable long roundId, @PathVariable long qaItemId,
            @Valid @RequestBody QaItemRequest request) {
        return ApiResponse.ok(interviewService.updateQa(projectId, roundId, qaItemId,
                request.questionText(), request.answerText(), request.sortOrder()));
    }

    @DeleteMapping("/qa-items/{qaItemId}")
    public ApiResponse<QaItemIdResponse> deleteQa(@PathVariable long projectId,
            @PathVariable long roundId, @PathVariable long qaItemId) {
        return ApiResponse.ok(new QaItemIdResponse(
                interviewService.deleteQa(projectId, roundId, qaItemId)));
    }

    @PostMapping("/translations")
    public ApiResponse<List<QaItemResponse>> translate(@PathVariable long projectId,
            @PathVariable long roundId) {
        return ApiResponse.ok(interviewService.translateRound(projectId, roundId));
    }

    @PutMapping("/qa-items/{qaItemId}/translation")
    public ApiResponse<QaItemResponse> updateTranslation(@PathVariable long projectId,
            @PathVariable long roundId, @PathVariable long qaItemId,
            @Valid @RequestBody QaTranslationRequest request) {
        return ApiResponse.ok(interviewService.updateTranslation(projectId, roundId, qaItemId,
                request.jpQuestionText(), request.jpAnswerText()));
    }

    @GetMapping("/review")
    public ApiResponse<ReviewResponse> getReview(@PathVariable long projectId,
            @PathVariable long roundId) {
        return ApiResponse.ok(interviewService.getReview(projectId, roundId));
    }

    @PostMapping("/review/generate")
    public ApiResponse<ReviewResponse> generateReview(@PathVariable long projectId,
            @PathVariable long roundId) {
        return ApiResponse.ok(interviewService.generateReview(projectId, roundId));
    }

    @PutMapping("/review")
    public ApiResponse<ReviewResponse> updateReview(@PathVariable long projectId,
            @PathVariable long roundId, @Valid @RequestBody SaveReviewRequest request) {
        return ApiResponse.ok(interviewService.updateReview(projectId, roundId,
                request.content()));
    }
}
