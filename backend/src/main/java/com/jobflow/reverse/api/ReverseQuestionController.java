package com.jobflow.reverse.api;

import java.util.List;

import com.jobflow.common.web.ApiResponse;
import com.jobflow.reverse.api.dto.CandidateListResponse;
import com.jobflow.reverse.api.dto.ReverseQuestionListResponse;
import com.jobflow.reverse.api.dto.ReverseQuestionResponse;
import com.jobflow.reverse.api.dto.RewriteItemsResponse;
import com.jobflow.reverse.api.dto.SaveReverseQuestionsRequest;
import com.jobflow.reverse.application.ReverseQuestionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/rounds/{roundId}/reverse-questions")
public class ReverseQuestionController {

    private final ReverseQuestionService reverseQuestionService;

    public ReverseQuestionController(ReverseQuestionService reverseQuestionService) {
        this.reverseQuestionService = reverseQuestionService;
    }

    @GetMapping
    public ApiResponse<ReverseQuestionListResponse> get(@PathVariable long projectId,
            @PathVariable long roundId) {
        return ApiResponse.ok(reverseQuestionService.get(projectId, roundId));
    }

    @PutMapping
    public ApiResponse<List<ReverseQuestionResponse>> save(@PathVariable long projectId,
            @PathVariable long roundId,
            @Valid @RequestBody SaveReverseQuestionsRequest request) {
        return ApiResponse.ok(reverseQuestionService.save(projectId, roundId, request.items()));
    }

    @PostMapping("/candidates")
    public ApiResponse<CandidateListResponse> candidates(@PathVariable long projectId,
            @PathVariable long roundId) {
        return ApiResponse.ok(ReverseQuestionApiMapper.toCandidates(
                reverseQuestionService.generateCandidates(projectId, roundId)));
    }

    @PostMapping("/rewrite")
    public ApiResponse<RewriteItemsResponse> rewrite(@PathVariable long projectId,
            @PathVariable long roundId) {
        return ApiResponse.ok(ReverseQuestionApiMapper.toRewriteItems(
                reverseQuestionService.rewrite(projectId, roundId)));
    }
}
