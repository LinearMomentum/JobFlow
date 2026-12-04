package com.jobflow.questionbank.api;

import com.jobflow.common.web.ApiResponse;
import com.jobflow.questionbank.api.dto.ImportResultResponse;
import com.jobflow.questionbank.api.dto.QuestionDetailResponse;
import com.jobflow.questionbank.application.QuestionBankService;
import com.jobflow.questionbank.application.QuestionImportService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/questions")
public class QuestionController {

    private final QuestionImportService importService;
    private final QuestionBankService questionBankService;

    public QuestionController(QuestionImportService importService,
            QuestionBankService questionBankService) {
        this.importService = importService;
        this.questionBankService = questionBankService;
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ImportResultResponse> importCsv(
            @RequestParam(value = "file", required = false) MultipartFile file) {
        return ApiResponse.ok(importService.importCsv(file));
    }

    @GetMapping("/{questionId}")
    public ApiResponse<QuestionDetailResponse> get(@PathVariable long questionId) {
        return ApiResponse.ok(questionBankService.getQuestion(questionId));
    }

    @PostMapping("/{questionId}/ai-explanation")
    public ApiResponse<QuestionDetailResponse> generateAiExplanation(
            @PathVariable long questionId) {
        return ApiResponse.ok(questionBankService.generateAiExplanation(questionId));
    }
}
