package com.jobflow.questionbank.api.dto;

import java.util.List;

public record ImportResultResponse(int total, int success, int skipped, int failed,
        List<ImportErrorResponse> errors) {
}
