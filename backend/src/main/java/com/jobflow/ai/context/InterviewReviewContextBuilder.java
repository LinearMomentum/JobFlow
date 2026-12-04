package com.jobflow.ai.context;

import java.util.List;

import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.AiRecordHistoryQuery;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.common.query.ReverseQuestionQuery;
import com.jobflow.interview.domain.QaItem;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * S3：面试复盘场景的上下文配方。
 */
@Component
public class InterviewReviewContextBuilder {

    private static final int MAX_ITEM_CHARS = 1500;
    private static final int MAX_SECTION_CHARS = 7000;

    private final ProjectQueryPort projectQueryPort;
    private final ReverseQuestionQuery reverseQuestionQuery;
    private final ObjectProvider<AiRecordHistoryQuery> aiRecordHistoryQuery;
    private final PromptLoader promptLoader;

    public InterviewReviewContextBuilder(ProjectQueryPort projectQueryPort,
            ReverseQuestionQuery reverseQuestionQuery,
            ObjectProvider<AiRecordHistoryQuery> aiRecordHistoryQuery,
            PromptLoader promptLoader) {
        this.projectQueryPort = projectQueryPort;
        this.reverseQuestionQuery = reverseQuestionQuery;
        this.aiRecordHistoryQuery = aiRecordHistoryQuery;
        this.promptLoader = promptLoader;
    }

    public AiPrompt build(long projectId, String roundName, List<QaItem> qaItems) {
        ProjectQueryPort.ProjectContext project = projectQueryPort.findContext(projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));

        StringBuilder user = new StringBuilder();
        appendProject(user, project);
        user.append("\n【当前轮次】\n").append(roundName).append('\n');

        user.append("\n【本轮问答】\n");
        int index = 1;
        for (QaItem item : qaItems) {
            user.append("Q").append(index).append("：")
                    .append(truncate(item.getQuestionText(), MAX_ITEM_CHARS)).append('\n')
                    .append("A").append(index).append("：")
                    .append(truncate(item.getAnswerText(), MAX_ITEM_CHARS)).append('\n');
            index++;
        }

        List<ReverseQuestionQuery.ReverseQuestionView> reverseQuestions =
                reverseQuestionQuery.findByRoundId(qaItems.isEmpty()
                        ? -1
                        : qaItems.get(0).getRoundId());
        user.append("\n【本轮逆質問】\n");
        if (reverseQuestions.isEmpty()) {
            user.append("（无记录）\n");
        }
        else {
            int questionIndex = 1;
            for (var question : reverseQuestions) {
                user.append(questionIndex++).append(". ")
                        .append(truncate(question.content(), MAX_ITEM_CHARS))
                        .append('\n');
            }
        }

        AiRecordHistoryQuery recordQuery = aiRecordHistoryQuery.getIfAvailable();
        user.append("\n【本项目 AI 生成记录】\n");
        if (recordQuery == null) {
            user.append("（无记录）\n");
        }
        else {
            List<AiRecordHistoryQuery.AiRecordHistoryItem> records =
                    recordQuery.findRecentByProject(projectId, 10);
            if (records.isEmpty()) {
                user.append("（无记录）\n");
            }
            else {
                int used = 0;
                for (var record : records) {
                    String block = "【场景】" + record.sceneType() + "\n"
                            + "【结果】" + truncate(record.resultText(), MAX_ITEM_CHARS) + "\n";
                    if (used + block.length() > MAX_SECTION_CHARS) {
                        user.append("（AI 生成记录已截断）\n");
                        break;
                    }
                    user.append(block);
                    used += block.length();
                }
            }
        }

        return new AiPrompt(promptLoader.load("interview-review.txt"), user.toString().trim());
    }

    private void appendProject(StringBuilder user, ProjectQueryPort.ProjectContext project) {
        user.append("【项目信息】\n")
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
