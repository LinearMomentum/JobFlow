package com.jobflow.ai.context;

import java.util.List;

import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.interview.domain.QaItem;
import org.springframework.stereotype.Component;

/**
 * S3：面试问答日语翻译场景的上下文配方。
 */
@Component
public class QaTranslationContextBuilder {

    private final PromptLoader promptLoader;

    public QaTranslationContextBuilder(PromptLoader promptLoader) {
        this.promptLoader = promptLoader;
    }

    public AiPrompt build(List<QaItem> items) {
        StringBuilder user = new StringBuilder();
        user.append("【本轮问答（中文）】\n");
        int index = 1;
        for (QaItem item : items) {
            user.append("### ").append(index++).append('\n')
                    .append("問題（中文）：").append(item.getQuestionText()).append('\n')
                    .append("回答（中文）：").append(item.getAnswerText()).append("\n\n");
        }
        return new AiPrompt(promptLoader.load("qa-translation.txt"), user.toString().trim());
    }
}
