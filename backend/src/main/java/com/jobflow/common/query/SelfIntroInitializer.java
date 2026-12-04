package com.jobflow.common.query;

/**
 * 跨模块命令端口：项目创建后初始化自我介绍记录。由 M2 实现。
 */
public interface SelfIntroInitializer {

    void initialize(long projectId);
}
