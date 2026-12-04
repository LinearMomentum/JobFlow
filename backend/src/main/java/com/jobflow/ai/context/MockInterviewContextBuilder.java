package com.jobflow.ai.context;

import java.util.List;

import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.query.InterviewReviewHistoryQuery;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * S3：模拟面试出题、点评、总结报告与回答翻译的上下文配方。
 *
 * <p>模拟面试不关联项目，只使用全部项目的已保存复盘和本次会话已答问答。</p>
 */
@Component
public class MockInterviewContextBuilder {

    private static final int MAX_REVIEW_ITEMS = 10;
    private static final int MAX_REVIEW_CHARS = 5000;
    private static final int MAX_REVIEW_ITEM_CHARS = 1200;
    private static final int MAX_QA_ITEMS = 20;
    private static final int MAX_QA_CHARS = 6000;
    private static final int MAX_QA_ITEM_CHARS = 1500;

    private final ObjectProvider<InterviewReviewHistoryQuery> reviewHistoryQuery;
    private final PromptLoader promptLoader;

    public MockInterviewContextBuilder(
            ObjectProvider<InterviewReviewHistoryQuery> reviewHistoryQuery,
            PromptLoader promptLoader) {
        this.reviewHistoryQuery = reviewHistoryQuery;
        this.promptLoader = promptLoader;
    }

    public AiPrompt buildQuestion(List<MockQa> answeredItems) {
        StringBuilder user = new StringBuilder();
        appendReviews(user);
        appendAnswers(user, answeredItems);
        user.append("\n上記を踏まえ、次に尋ねる質問を日本語で1つだけ生成してください。\n");
        return new AiPrompt(promptLoader.load("mock-question.txt"), user.toString().trim());
    }

    public AiPrompt buildFeedback(List<MockQa> answeredItems) {
        StringBuilder user = new StringBuilder();
        appendReviews(user);
        appendAnswers(user, answeredItems);
        return new AiPrompt(promptLoader.load("mock-feedback.txt"), user.toString().trim());
    }

    public AiPrompt buildReport(List<MockQa> answeredItems, String feedback) {
        StringBuilder user = new StringBuilder();
        appendAnswers(user, answeredItems);
        user.append("\n【今回の面接に対する点评】\n")
                .append(truncate(feedback, MAX_QA_CHARS));
        return new AiPrompt(promptLoader.load("mock-report.txt"), user.toString().trim());
    }

    public AiPrompt buildTranslation(List<String> answers) {
        StringBuilder user = new StringBuilder();
        user.append("【今回の模擬面接の回答（中国語）】\n");
        int index = 1;
        for (String answer : answers) {
            user.append("### ").append(index++).append('\n')
                    .append("回答（中文）：").append(truncate(answer, MAX_QA_ITEM_CHARS))
                    .append("\n\n");
        }
        return new AiPrompt(promptLoader.load("mock-translation.txt"), user.toString().trim());
    }

    private void appendReviews(StringBuilder user) {
        InterviewReviewHistoryQuery query = reviewHistoryQuery.getIfAvailable();
        List<InterviewReviewHistoryQuery.ReviewHistoryItem> reviews = query == null
                ? List.of()
                : query.findRecentAll(MAX_REVIEW_ITEMS);

        user.append("【過去の面接振り返り（全プロジェクト）】\n");
        if (reviews.isEmpty()) {
            user.append("（なし）\n");
            return;
        }
        int used = 0;
        for (var review : reviews) {
            String block = "■ " + review.projectName() + " / 第" + review.roundNo() + "回\n"
                    + truncate(review.content(), MAX_REVIEW_ITEM_CHARS) + "\n";
            if (used + block.length() > MAX_REVIEW_CHARS) {
                user.append("（振り返りは上限まで使用し、以降は省略）\n");
                break;
            }
            user.append(block);
            used += block.length();
        }
    }

    private void appendAnswers(StringBuilder user, List<MockQa> answeredItems) {
        user.append("\n【今回の模擬面接でこれまでの回答】\n");
        if (answeredItems == null || answeredItems.isEmpty()) {
            user.append("（まだ回答はありません）\n");
            return;
        }
        int used = 0;
        int index = 1;
        for (MockQa item : answeredItems) {
            String block = "Q" + index + "：" + truncate(item.question(), MAX_QA_ITEM_CHARS) + "\n"
                    + "A" + index + "：" + truncate(item.answer(), MAX_QA_ITEM_CHARS) + "\n";
            if (index > MAX_QA_ITEMS || used + block.length() > MAX_QA_CHARS) {
                user.append("（回答は上限まで使用し、以降は省略）\n");
                break;
            }
            user.append(block);
            used += block.length();
            index++;
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "…（省略）";
    }

    public record MockQa(String question, String answer) {
    }
}
