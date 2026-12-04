package com.jobflow.selfintro.application;

import java.time.Clock;
import java.time.Instant;

import com.jobflow.ai.application.AiTaskService;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.AiRecordAppendPort;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.selfintro.domain.ProjectSelfIntro;
import com.jobflow.selfintro.domain.SelfIntroStatus;
import com.jobflow.selfintro.infrastructure.ProjectSelfIntroJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 结果落库：业务结果、M5 记录、任务成功状态在同一事务内提交。
 */
@Service
public class SelfIntroDraftCompletionService {

    private final ProjectSelfIntroJpaRepository introRepository;
    private final AiRecordAppendPort aiRecordAppendPort;
    private final AiTaskService aiTaskService;
    private final ProjectQueryPort projectQueryPort;
    private final Clock clock;

    public SelfIntroDraftCompletionService(ProjectSelfIntroJpaRepository introRepository,
            AiRecordAppendPort aiRecordAppendPort, AiTaskService aiTaskService,
            ProjectQueryPort projectQueryPort, Clock clock) {
        this.introRepository = introRepository;
        this.aiRecordAppendPort = aiRecordAppendPort;
        this.aiTaskService = aiTaskService;
        this.projectQueryPort = projectQueryPort;
        this.clock = clock;
    }

    @Transactional
    public void complete(long taskId, long projectId, String sceneType, String triggerText,
            String resultText) {
        if (!aiTaskService.isRunning(taskId)) {
            return;
        }
        ProjectSelfIntro intro = introRepository.findByProjectId(projectId)
                .orElseGet(() -> ProjectSelfIntro.create(projectId, SelfIntroStatus.NONE));
        intro.applyGenerated(resultText, SelfIntroStatus.SOURCE_INITIAL, Instant.now(clock));
        introRepository.save(intro);
        aiRecordAppendPort.append(projectId, sceneType, triggerText, resultText);
        aiTaskService.markSucceeded(taskId);
        projectQueryPort.touch(projectId);
    }

    @Transactional
    public void applyRewrite(long projectId, String triggerText, String resultText) {
        ProjectSelfIntro intro = introRepository.findByProjectId(projectId)
                .filter(ProjectSelfIntro::hasFinal)
                .orElseThrow(() -> new BusinessException(ErrorCode.SELF_INTRO_FINAL_REQUIRED));
        intro.applyGenerated(resultText, SelfIntroStatus.SOURCE_REWRITE, Instant.now(clock));
        introRepository.save(intro);
        aiRecordAppendPort.append(projectId, "self_intro_rewrite", triggerText, resultText);
        projectQueryPort.touch(projectId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(long projectId) {
        introRepository.findByProjectId(projectId).ifPresent(intro -> {
            if (SelfIntroStatus.GENERATING.equals(intro.getDraftStatus())) {
                intro.markFailed();
                introRepository.save(intro);
                projectQueryPort.touch(projectId);
            }
        });
    }
}
