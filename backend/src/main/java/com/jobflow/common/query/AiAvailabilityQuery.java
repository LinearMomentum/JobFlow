package com.jobflow.common.query;

/**
 * 跨模块只读端口：AI 是否已配置并启用。由 S2 实现。
 */
public interface AiAvailabilityQuery {

    boolean isConfigured();
}
