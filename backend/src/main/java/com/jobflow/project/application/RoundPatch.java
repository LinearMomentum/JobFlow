package com.jobflow.project.application;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 轮次部分更新。key 为字段名，value 已由接口层转换为对应类型。
 */
public record RoundPatch(Map<String, Object> fields) {

    public RoundPatch {
        fields = fields == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }
}
