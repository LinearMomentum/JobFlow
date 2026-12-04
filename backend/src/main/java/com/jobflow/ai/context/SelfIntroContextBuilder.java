package com.jobflow.ai.context;

import java.util.List;

import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.AiRecordHistoryQuery;
import com.jobflow.common.query.InterviewReviewHistoryQuery;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.common.query.SelfIntroHistoryQuery;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * S3：自我介绍场景的上下文配方与截断。
 */
@Component
public class SelfIntroContextBuilder {

    private static final int MAX_ITEMS = 10;
    private static final int MAX_SECTION_CHARS = 6000;
    private static final int MAX_ITEM_CHARS = 1500;

    private final ProjectQueryPort projectQueryPort;
    private final ObjectProvider<SelfIntroHistoryQuery> selfIntroHistoryQuery;
    private final ObjectProvider<InterviewReviewHistoryQuery> reviewHistoryQuery;
    private final ObjectProvider<AiRecordHistoryQuery> aiRecordHistoryQuery;
    private final PromptLoader promptLoader;

    public SelfIntroContextBuilder(ProjectQueryPort projectQueryPort,
            ObjectProvider<SelfIntroHistoryQuery> selfIntroHistoryQuery,
            ObjectProvider<InterviewReviewHistoryQuery> reviewHistoryQuery,
            ObjectProvider<AiRecordHistoryQuery> aiRecordHistoryQuery,
            PromptLoader promptLoader) {
        this.projectQueryPort = projectQueryPort;
        this.selfIntroHistoryQuery = selfIntroHistoryQuery;
        this.reviewHistoryQuery = reviewHistoryQuery;
        this.aiRecordHistoryQuery = aiRecordHistoryQuery;
        this.promptLoader = promptLoader;
    }

    public AiPrompt buildInitial(long projectId) {
        return build(projectId, null, "self-intro-initial.txt");
    }

    public AiPrompt buildRewrite(long projectId, String currentFinalContent) {
        return build(projectId, currentFinalContent, "self-intro-rewrite.txt");
    }

    private AiPrompt build(long projectId, String currentFinalContent, String promptName) {
        ProjectQueryPort.ProjectContext project = projectQueryPort.findContext(projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));

        StringBuilder user = new StringBuilder();
        appendProject(user, project);
        appendSelfIntros(user, projectId);
        appendReviews(user, projectId);
        appendAiRecords(user, projectId);
        if (currentFinalContent != null) {
            user.append("\n【当前项目最终版（改写底稿）】\n")
                    .append(truncate(currentFinalContent, MAX_SECTION_CHARS))
                    .append('\n');
        }

        return new AiPrompt(promptLoader.load(promptName), user.toString().trim());
    }

    private void appendProject(StringBuilder user, ProjectQueryPort.ProjectContext project) {
        user.append("【本项目信息】\n")
                .append("项目名称：").append(project.projectName()).append('\n')
                .append("项目类型：").append(project.projectType()).append('\n')
                .append("客户公司：").append(nullToDash(project.companyName())).append('\n')
                .append("公司性质：").append(nullToDash(project.companyNature())).append('\n')
                .append("公司地址：").append(nullToDash(project.companyAddress())).append('\n')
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

    private void appendSelfIntros(StringBuilder user, long projectId) {
        SelfIntroHistoryQuery query = selfIntroHistoryQuery.getIfAvailable();
        if (query == null) {
            return;
        }
        List<SelfIntroHistoryQuery.SelfIntroHistoryItem> items =
                query.findRecentExcludingProject(projectId, MAX_ITEMS);
        if (items == null || items.isEmpty()) {
            return;
        }
        user.append("\n【历史自我介绍（其他项目）】\n");
        int used = 0;
        for (var item : items) {
            String block = "【项目】" + item.projectName() + "\n"
                    + truncate(item.finalContent(), MAX_ITEM_CHARS) + "\n";
            if (used + block.length() > MAX_SECTION_CHARS) {
                user.append("（历史自我介绍已截断）\n");
                break;
            }
            user.append(block);
            used += block.length();
        }
    }

    private void appendReviews(StringBuilder user, long projectId) {
        InterviewReviewHistoryQuery query = reviewHistoryQuery.getIfAvailable();
        if (query == null) {
            return;
        }
        List<InterviewReviewHistoryQuery.ReviewHistoryItem> items =
                query.findRecentExcludingProject(projectId, MAX_ITEMS);
        if (items == null || items.isEmpty()) {
            return;
        }
        user.append("\n【历史面试复盘（其他项目）】\n");
        int used = 0;
        for (var item : items) {
            String block = "【项目】" + item.projectName() + " 第" + item.roundNo() + "轮\n"
                    + truncate(item.content(), MAX_ITEM_CHARS) + "\n";
            if (used + block.length() > MAX_SECTION_CHARS) {
                user.append("（历史复盘已截断）\n");
                break;
            }
            user.append(block);
            used += block.length();
        }
    }

    private void appendAiRecords(StringBuilder user, long projectId) {
        AiRecordHistoryQuery query = aiRecordHistoryQuery.getIfAvailable();
        if (query == null) {
            return;
        }
        List<AiRecordHistoryQuery.AiRecordHistoryItem> items =
                query.findRecentExcludingProject(projectId, MAX_ITEMS);
        if (items == null || items.isEmpty()) {
            return;
        }
        user.append("\n【历史 AI 生成记录（其他项目）】\n");
        int used = 0;
        for (var item : items) {
            String block = "【场景】" + item.sceneType() + "\n"
                    + "【结果】" + truncate(item.resultText(), MAX_ITEM_CHARS) + "\n";
            if (used + block.length() > MAX_SECTION_CHARS) {
                user.append("（历史 AI 记录已截断）\n");
                break;
            }
            user.append(block);
            used += block.length();
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength) + "…（已截断）";
    }

    private String nullToDash(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }
}
