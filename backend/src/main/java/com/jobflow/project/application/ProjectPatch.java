package com.jobflow.project.application;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 项目部分更新。key 为字段名，value 为字段值；value 为 null 表示显式清空可空字段。
 */
public record ProjectPatch(Map<String, String> fields) {

    public ProjectPatch {
        fields = fields == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }
}
