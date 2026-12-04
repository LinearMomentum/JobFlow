package com.jobflow.reverse.application;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;

/**
 * 将 AI 返回的自由文本解析为逆质问条目，每行一条。
 */
public final class ReverseQuestionTextParser {

    private static final int MAX_ITEMS = 20;
    private static final String PREFIX_PATTERN =
            "^\\s*(?:[-*•・]|\\d{1,2}\\s*[.、)]|[①-⑳])\\s*";

    private ReverseQuestionTextParser() {
    }

    public static List<String> parse(String text) {
        Set<String> unique = new LinkedHashSet<>();
        if (text != null) {
            for (String rawLine : text.split("\\r?\\n")) {
                String line = rawLine.replaceFirst(PREFIX_PATTERN, "").trim();
                if (line.length() < 2) {
                    continue;
                }
                unique.add(line);
                if (unique.size() >= MAX_ITEMS) {
                    break;
                }
            }
        }
        List<String> result = new ArrayList<>(unique);
        if (result.isEmpty()) {
            throw new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 未返回可用的逆质问");
        }
        return result;
    }
}
