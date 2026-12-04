package com.jobflow.common.query;

/**
 * 跨模块删除端口：各业务模块提供清理本项目域数据的实现。
 *
 * <p>M1 删除项目时按注册顺序调用所有实现；无实现时跳过。</p>
 */
public interface ProjectScopedDataCleaner {

    void deleteByProjectId(long projectId);
}
