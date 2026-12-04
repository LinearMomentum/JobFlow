package com.jobflow.common.web;

import java.util.List;

public record ApiError(String code, String message, List<FieldErrorDetail> details) {

    public ApiError {
        details = details == null ? List.of() : List.copyOf(details);
    }

    public static ApiError of(String code, String message, List<FieldErrorDetail> details) {
        return new ApiError(code, message, details);
    }
}
