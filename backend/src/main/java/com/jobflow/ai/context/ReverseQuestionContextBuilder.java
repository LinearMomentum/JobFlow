package com.jobflow.ai.context;

import java.util.List;

import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.query.ProjectQueryPort;
import org.springframework.stereotype.Component;

/**
 * S3：逆质问候选与改写场景的上下文配方。
 */
@Component
public class ReverseQuestionContextBuilder {

    private static final int MAX_REVIEW_CHARS = 6000;
    private static final int MAX_ITEM_CHARS = 1000;

    private final PromptLoader promptLoader;

    public ReverseQuestionContextBuilder(PromptLoader promptLoader) {
        this.promptLoader = promptLoader;
    }

    public AiPrompt buildCandidates(ProjectQueryPort.ProjectContext project) {
        StringBuilder user = new StringBuilder();
        appendProject(user, project);
        return new AiPrompt(promptLoader.load("reverse-question-initial.txt"), user.toString().trim());
    }

    public AiPrompt buildRewrite(ProjectQueryPort.ProjectContext project, String previousRoundName,
            List<String> previousQuestions, String previousReview) {
        StringBuilder user = new StringBuilder();
        appendProject(user, project);
        user.append("\n【上一轮信息】\n")
                .append("轮次：").append(previousRoundName).append('\n');
        user.append("【上一轮逆質問】\n");
        if (previousQuestions == null || previousQuestions.isEmpty()) {
            user.append("（无记录）\n");
        }
        else {
            int index = 1;
            for (String question : previousQuestions) {
                user.append(index++).append(". ")
                        .append(truncate(question, MAX_ITEM_CHARS))
                        .append('\n');
            }
        }
        user.append("【上一轮复盘】\n")
                .append(truncate(previousReview, MAX_REVIEW_CHARS))
                .append('\n');
        return new AiPrompt(promptLoader.load("reverse-question-rewrite.txt"), user.toString().trim());
    }

    private void appendProject(StringBuilder user, ProjectQueryPort.ProjectContext project) {
        user.append("【本项目信息】\n")
                .append("项目名称：").append(project.projectName()).append('\n')
                .append("客户公司：").append(nullToDash(project.companyName())).append('\n')
                .append("公司性质：").append(nullToDash(project.companyNature())).append('\n')
                .append("业务范围：").append(nullToDash(project.companyScope())).append('\n');
        if ("case_interview".equals(project.projectType())) {
            user.append("案件名称：").append(nullToDash(project.caseTitle())).append('\n')
                    .append("案件详情：").append(nullToDash(project.caseDescription())).append('\n');
        }
        else {
            user.append("岗位名称：").append(nullToDash(project.jobTitle())).append('\n')
                    .append("岗位介绍：").append(nullToDash(project.jobDescription())).append('\n');
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "…（已截断）";
    }

    private String nullToDash(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }
}
