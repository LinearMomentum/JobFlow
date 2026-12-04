package com.jobflow.questionbank.api.dto;

import java.util.List;

/**
 * 题目共用材料；无共用材料时为 null。
 */
public record PassageResponse(Long id, String text, List<String> imageUrls) {
}
