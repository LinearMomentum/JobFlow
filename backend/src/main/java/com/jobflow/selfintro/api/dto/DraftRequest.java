package com.jobflow.selfintro.api.dto;

public record DraftRequest(Boolean overwritePending) {

    public boolean overwrite() {
        return Boolean.TRUE.equals(overwritePending);
    }
}
