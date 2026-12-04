package com.jobflow.ai.application;

import com.jobflow.common.query.AiAvailabilityQuery;
import org.springframework.stereotype.Component;

@Component
public class AiAvailabilityAdapter implements AiAvailabilityQuery {

    private final AiConfigService aiConfigService;

    public AiAvailabilityAdapter(AiConfigService aiConfigService) {
        this.aiConfigService = aiConfigService;
    }

    @Override
    public boolean isConfigured() {
        return aiConfigService.isConfigured();
    }
}
