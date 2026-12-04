package com.jobflow.ai.api.dto;

import java.time.Instant;

public record ConnectionTestResponse(boolean connected, String errorCode, String message,
        Instant testedAt) {
}
