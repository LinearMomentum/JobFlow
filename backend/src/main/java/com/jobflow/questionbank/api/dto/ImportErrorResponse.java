package com.jobflow.questionbank.api.dto;

public record ImportErrorResponse(int rowNumber, String field, String message) {
}
