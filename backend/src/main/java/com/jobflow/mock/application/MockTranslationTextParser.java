package com.jobflow.mock.application;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;

/**
 * 解析模拟面试回答的日语翻译结果，格式为：
 *
 * <pre>
 * ### 1
 * 回答：...
 * ### 2
 * 回答：...
 * </pre>
 */
public final class MockTranslationTextParser {

    private static final Pattern MARKER =
            Pattern.compile("^#{1,3}\\s*(\\d+)\\s*[:：]?\\s*$");
    private static final Pattern ANSWER =
            Pattern.compile("^(?:回答|Answer)\\s*[：:]\\s*(.*)$");

    private MockTranslationTextParser() {
    }

    public static List<String> parse(String text, int expectedCount) {
        if (text == null || text.isBlank()) {
            throw invalid();
        }
        List<String> results = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean started = false;

        for (String rawLine : text.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (MARKER.matcher(line).matches()) {
                if (started) {
                    results.add(current.toString().trim());
                }
                current.setLength(0);
                started = true;
                continue;
            }
            Matcher answerMatcher = ANSWER.matcher(line);
            if (answerMatcher.matches()) {
                if (!started) {
                    started = true;
                }
                appendLine(current, answerMatcher.group(1));
                continue;
            }
            if (line.isEmpty()) {
                continue;
            }
            if (!started) {
                started = true;
            }
            appendLine(current, line);
        }
        if (started) {
            results.add(current.toString().trim());
        }

        if (results.size() != expectedCount || results.stream().anyMatch(String::isBlank)) {
            throw invalid();
        }
        return results;
    }

    private static void appendLine(StringBuilder target, String line) {
        if (target.length() > 0) {
            target.append('\n');
        }
        target.append(line);
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 翻译结果格式不正确");
    }
}
