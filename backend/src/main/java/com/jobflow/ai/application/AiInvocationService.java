package com.jobflow.ai.application;

import com.jobflow.ai.provider.AiConfigSnapshot;
import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.ai.provider.AiProvider;
import org.springframework.stereotype.Service;

/**
 * S2 统一 AI 调用入口；调用方不接触 endpoint / API Key。
 */
@Service
public class AiInvocationService {

    private final AiConfigService aiConfigService;
    private final AiProvider aiProvider;

    public AiInvocationService(AiConfigService aiConfigService, AiProvider aiProvider) {
        this.aiConfigService = aiConfigService;
        this.aiProvider = aiProvider;
    }

    public String invoke(AiPrompt prompt) {
        AiConfigSnapshot snapshot = aiConfigService.requireSnapshot();
        return aiProvider.complete(snapshot, prompt);
    }
}
