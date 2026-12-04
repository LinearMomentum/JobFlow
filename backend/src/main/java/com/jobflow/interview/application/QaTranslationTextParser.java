package com.jobflow.interview.application;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;

/**
 * 解析 AI 返回的日中翻译文本，格式为：
 *
 * <pre>
 * ### 1
 * 質問：...
 * 回答：...
 * </pre>
 */
public final class QaTranslationTextParser {

    private static final Pattern MARKER = Pattern.compile("^#{1,3}\\s*\\d+.*$");
    private static final Pattern QUESTION = Pattern.compile("^(?:質問|问题|問題|Question)\\s*[：:]\\s*(.*)$");
    private static final Pattern ANSWER = Pattern.compile("^(?:回答|Answer)\\s*[：:]\\s*(.*)$");

    private QaTranslationTextParser() {
    }

    public static List<Translation> parse(String text, int expectedCount) {
        List<Translation> result = new ArrayList<>();
        if (text == null) {
            throw invalid();
        }
        StringBuilder question = new StringBuilder();
        StringBuilder answer = new StringBuilder();
        String currentField = null;
        boolean started = false;

        for (String rawLine : text.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (MARKER.matcher(line).matches()) {
                if (started) {
                    result.add(finish(question, answer));
                }
                question.setLength(0);
                answer.setLength(0);
                currentField = null;
                started = true;
                continue;
            }
            var questionMatcher = QUESTION.matcher(line);
            if (questionMatcher.matches()) {
                currentField = "Q";
                question.append(questionMatcher.group(1));
                continue;
            }
            var answerMatcher = ANSWER.matcher(line);
            if (answerMatcher.matches()) {
                currentField = "A";
                answer.append(answerMatcher.group(1));
                continue;
            }
            if (line.isEmpty()) {
                continue;
            }
            if ("Q".equals(currentField)) {
                question.append('\n').append(line);
            }
            else if ("A".equals(currentField)) {
                answer.append('\n').append(line);
            }
        }
        if (started) {
            result.add(finish(question, answer));
        }

        if (result.size() != expectedCount || result.stream().anyMatch(item -> !item.valid())) {
            throw invalid();
        }
        return result;
    }

    private static Translation finish(StringBuilder question, StringBuilder answer) {
        return new Translation(question.toString().trim(), answer.toString().trim());
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.AI_PROVIDER_ERROR, "AI 翻译结果格式不正确");
    }

    public record Translation(String jpQuestionText, String jpAnswerText) {

        boolean valid() {
            return jpQuestionText != null && !jpQuestionText.isBlank()
                    && jpAnswerText != null && !jpAnswerText.isBlank();
        }
    }
}
