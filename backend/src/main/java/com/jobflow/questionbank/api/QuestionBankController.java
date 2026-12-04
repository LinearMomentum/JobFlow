package com.jobflow.questionbank.api;

import com.jobflow.common.web.ApiResponse;
import com.jobflow.questionbank.api.dto.PracticeStatsResponse;
import com.jobflow.questionbank.api.dto.QuestionBankSummaryResponse;
import com.jobflow.questionbank.api.dto.QuestionCategoryListResponse;
import com.jobflow.questionbank.application.PracticeSessionService;
import com.jobflow.questionbank.application.QuestionBankService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/question-bank")
public class QuestionBankController {

    private final QuestionBankService questionBankService;
    private final PracticeSessionService practiceSessionService;

    public QuestionBankController(QuestionBankService questionBankService,
            PracticeSessionService practiceSessionService) {
        this.questionBankService = questionBankService;
        this.practiceSessionService = practiceSessionService;
    }

    @GetMapping("/summary")
    public ApiResponse<QuestionBankSummaryResponse> summary() {
        return ApiResponse.ok(questionBankService.summary());
    }

    @GetMapping("/categories")
    public ApiResponse<QuestionCategoryListResponse> categories(
            @RequestParam String examCode) {
        return ApiResponse.ok(questionBankService.categories(examCode));
    }

    @GetMapping("/stats")
    public ApiResponse<PracticeStatsResponse> stats() {
        return ApiResponse.ok(practiceSessionService.stats());
    }
}
