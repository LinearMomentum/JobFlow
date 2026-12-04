package com.jobflow.project.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * 项目类型。数据库与 JSON 使用 {@code company_interview} / {@code case_interview}。
 */
public enum ProjectType {

    COMPANY_INTERVIEW("company_interview"),
    CASE_INTERVIEW("case_interview");

    private final String value;

    ProjectType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static Optional<ProjectType> fromValue(String value) {
        return Arrays.stream(values())
                .filter(type -> type.value.equals(value))
                .findFirst();
    }

    public static boolean isSupported(String value) {
        return fromValue(value).isPresent();
    }
}
