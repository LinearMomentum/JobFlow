package com.jobflow.reverse.api.dto;

import java.util.List;

public record CandidateListResponse(List<CandidateResponse> candidates) {

    public record CandidateResponse(String content) {
    }
}
