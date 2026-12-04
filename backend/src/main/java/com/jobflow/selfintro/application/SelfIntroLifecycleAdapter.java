package com.jobflow.selfintro.application;

import com.jobflow.common.query.SelfIntroInitialDraftTrigger;
import com.jobflow.common.query.SelfIntroInitializer;
import org.springframework.stereotype.Component;

@Component
public class SelfIntroLifecycleAdapter implements SelfIntroInitializer,
        SelfIntroInitialDraftTrigger {

    private final SelfIntroService selfIntroService;

    public SelfIntroLifecycleAdapter(SelfIntroService selfIntroService) {
        this.selfIntroService = selfIntroService;
    }

    @Override
    public void initialize(long projectId) {
        selfIntroService.initialize(projectId);
    }

    @Override
    public Long triggerInitialDraft(long projectId) {
        return selfIntroService.triggerInitialDraft(projectId);
    }
}
