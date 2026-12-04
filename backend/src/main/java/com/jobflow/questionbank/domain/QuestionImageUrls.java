package com.jobflow.questionbank.domain;

import java.util.List;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 题目图片 URL 以 JSON 数组保存；题干和选项通过 {{fig:N}} 引用数组下标。
 */
public final class QuestionImageUrls {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private QuestionImageUrls() {
    }

    /**
     * 宽松解析：数据库中的历史/异常值不应导致读取接口失败。
     */
    public static List<String> parse(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return parseStrict(json);
        }
        catch (IllegalArgumentException ex) {
            return List.of();
        }
    }

    public static List<String> parseStrict(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> values = MAPPER.readValue(json, new TypeReference<List<String>>() {
            });
            return values.stream()
                    .filter(value -> value != null && !value.isBlank())
                    .map(String::trim)
                    .toList();
        }
        catch (Exception ex) {
            throw new IllegalArgumentException("image_urls 必须为 JSON 字符串数组", ex);
        }
    }

    public static String toJson(List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(urls);
        }
        catch (Exception ex) {
            throw new IllegalStateException("无法序列化图片 URL", ex);
        }
    }
}
