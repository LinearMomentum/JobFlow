package com.jobflow.ai.domain;

/**
 * 异步 AI 任务处理器；由发起业务模块实现，负责生成并保存业务结果。
 */
public interface AiTaskHandler {

    String taskType();

    /**
     * 在任务已被标记为 running 后执行；失败时抛出异常由任务框架记录。
     */
    void execute(long taskId);
}
