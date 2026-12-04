package com.jobflow.reverse.api;

import java.util.List;

import com.jobflow.reverse.api.dto.CandidateListResponse;
import com.jobflow.reverse.api.dto.ReverseQuestionResponse;
import com.jobflow.reverse.api.dto.RewriteItemsResponse;
import com.jobflow.reverse.domain.ReverseQuestion;

public final class ReverseQuestionApiMapper {

    private ReverseQuestionApiMapper() {
    }

    public static ReverseQuestionResponse toResponse(ReverseQuestion question) {
        return new ReverseQuestionResponse(question.getId(), question.getContent(),
                question.getNote(), question.getSortOrder());
    }

    public static CandidateListResponse toCandidates(List<String> candidates) {
        return new CandidateListResponse(candidates.stream()
                .map(CandidateListResponse.CandidateResponse::new)
                .toList());
    }

    public static RewriteItemsResponse toRewriteItems(List<String> items) {
        return new RewriteItemsResponse(items.stream()
                .map(RewriteItemsResponse.RewriteItemResponse::new)
                .toList());
    }
}
