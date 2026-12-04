package com.jobflow.common.query;

/**
 * 跨模块命令端口：追加项目级 AI 生成记录。由 M5 实现。
 */
public interface AiRecordAppendPort {

    void append(long projectId, String sceneType, String triggerText, String resultText);
}
