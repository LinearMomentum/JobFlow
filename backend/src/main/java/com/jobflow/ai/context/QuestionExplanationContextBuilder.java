package com.jobflow.ai.context;

import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.questionbank.domain.Question;
import com.jobflow.questionbank.domain.QuestionImageUrls;
import com.jobflow.questionbank.domain.QuestionPassage;
import org.springframework.stereotype.Component;

/**
 * S3：题目 AI 解析场景的上下文配方（材料 + 题干 + 选项 + 正确答案）。
 */
@Component
public class QuestionExplanationContextBuilder {

    private final PromptLoader promptLoader;

    public QuestionExplanationContextBuilder(PromptLoader promptLoader) {
        this.promptLoader = promptLoader;
    }

    public AiPrompt build(Question question, QuestionPassage passage) {
        StringBuilder user = new StringBuilder();
        user.append("【資格】").append(examLabel(question.getExamCode())).append('\n');
        appendPassage(user, passage);
        user.append("【問題】\n").append(question.getQuestionText()).append("\n\n")
                .append("【選択肢】\n");
        int optionIndex = 0;
        for (String option : question.getOptions()) {
            user.append((char) ('A' + optionIndex++)).append(". ").append(option).append('\n');
        }
        user.append('\n').append("【正解】").append(question.getAnswer());
        return new AiPrompt(promptLoader.load("question-explanation.txt"),
                user.toString().trim());
    }

    private void appendPassage(StringBuilder user, QuestionPassage passage) {
        if (passage == null) {
            return;
        }
        user.append("【共通材料】\n");
        if (passage.getPassageText() != null && !passage.getPassageText().isBlank()) {
            user.append(passage.getPassageText()).append('\n');
        }
        else if (!QuestionImageUrls.parse(passage.getPassageImageUrls()).isEmpty()) {
            user.append("（本題の材料は画像です。問題文と選択肢を踏まえて解説してください）\n");
        }
        user.append('\n');
    }

    private String examLabel(String examCode) {
        return switch (examCode) {
            case "ap" -> "応用情報技術者";
            case "fe" -> "基本情報技術者";
            case "toeic" -> "TOEIC";
            case "spi" -> "SPI";
            case "jlpt_n1" -> "JLPT N1";
            default -> examCode;
        };
    }
}
