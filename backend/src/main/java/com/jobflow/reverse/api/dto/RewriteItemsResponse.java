package com.jobflow.reverse.api.dto;

import java.util.List;

public record RewriteItemsResponse(List<RewriteItemResponse> items) {

    public record RewriteItemResponse(String content) {
    }
}
