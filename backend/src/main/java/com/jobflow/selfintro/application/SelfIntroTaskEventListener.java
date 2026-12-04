package com.jobflow.selfintro.application;

import com.jobflow.ai.application.event.AiTaskFailedEvent;
import com.jobflow.ai.application.event.AiTaskScheduledEvent;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.selfintro.domain.ProjectSelfIntro;
import com.jobflow.selfintro.domain.SelfIntroStatus;
import com.jobflow.selfintro.infrastructure.ProjectSelfIntroJpaRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class SelfIntroTaskEventListener {

    private final ProjectSelfIntroJpaRepository introRepository;

    public SelfIntroTaskEventListener(ProjectSelfIntroJpaRepository introRepository) {
        this.introRepository = introRepository;
    }

    @EventListener
    public void onScheduled(AiTaskScheduledEvent event) {
        if (!AiTask.TYPE_SELF_INTRO_INITIAL.equals(event.taskType())) {
            return;
        }
        ProjectSelfIntro intro = introRepository.findByProjectId(event.projectId())
                .orElseGet(() -> ProjectSelfIntro.create(event.projectId(), SelfIntroStatus.NONE));
        intro.markGenerating();
        introRepository.save(intro);
    }

    @EventListener
    public void onFailed(AiTaskFailedEvent event) {
        if (!AiTask.TYPE_SELF_INTRO_INITIAL.equals(event.taskType())) {
            return;
        }
        introRepository.findByProjectId(event.projectId()).ifPresent(intro -> {
            intro.markFailed();
            introRepository.save(intro);
        });
    }
}
