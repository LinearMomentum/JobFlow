package com.jobflow.common.query;

/**
 * 跨模块只读端口：模拟面试会话的任务目标状态。由 M6 实现。
 */
public interface MockSessionTaskQuery {

    boolean exists(long sessionId);

    boolean isEnded(long sessionId);

    boolean hasFeedback(long sessionId);
}
