package com.jobflow.common.query;

/**
 * 跨模块只读端口：指定项目与任务类型是否有活动 AI 任务。由 S2 实现。
 */
public interface ActiveAiTaskQuery {

    boolean hasActiveTask(long projectId, String taskType);
}
