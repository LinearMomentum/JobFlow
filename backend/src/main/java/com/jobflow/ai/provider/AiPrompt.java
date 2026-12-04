package com.jobflow.ai.provider;

/**
 * 内部提示词：系统提示词与用户上下文；不展示给用户。
 */
public record AiPrompt(String systemPrompt, String userPrompt) {
}
