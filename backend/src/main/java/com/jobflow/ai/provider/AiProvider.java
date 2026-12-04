package com.jobflow.ai.provider;

public interface AiProvider {

    String complete(AiConfigSnapshot config, AiPrompt prompt);
}
