package com.jobflow.common.query;

/**
 * 跨模块命令端口：非首个项目创建后触发异步初稿。由 M2 实现。
 */
public interface SelfIntroInitialDraftTrigger {

    /**
     * @return AI 任务 id；未触发时返回 null
     */
    Long triggerInitialDraft(long projectId);
}
