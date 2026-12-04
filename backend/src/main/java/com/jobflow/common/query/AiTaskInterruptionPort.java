package com.jobflow.common.query;

/**
 * 跨模块命令端口：中断指定项目与任务类型的活动 AI 任务。由 S2 实现。
 */
public interface AiTaskInterruptionPort {

    void interruptActiveTasks(long projectId, String taskType);
}
