package com.jobflow.selfintro.domain;

public final class SelfIntroStatus {

    public static final String NONE = "none";
    public static final String NOT_GENERATED = "not_generated";
    public static final String GENERATING = "generating";
    public static final String GENERATED = "generated";
    public static final String FAILED = "failed";

    public static final String SOURCE_INITIAL = "initial";
    public static final String SOURCE_REWRITE = "rewrite";

    private SelfIntroStatus() {
    }
}
