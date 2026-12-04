package com.jobflow.selfintro.application;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.jobflow.ai.application.AiTaskService;
import com.jobflow.ai.context.SelfIntroContextBuilder;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.ai.provider.AiPrompt;
import com.jobflow.ai.application.AiInvocationService;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.ActiveAiTaskQuery;
import com.jobflow.common.query.AiAvailabilityQuery;
import com.jobflow.common.query.AiTaskInterruptionPort;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.selfintro.api.SelfIntroApiMapper;
import com.jobflow.selfintro.api.dto.SelfIntroResponse;
import com.jobflow.selfintro.domain.ProjectAttachment;
import com.jobflow.selfintro.domain.ProjectSelfIntro;
import com.jobflow.selfintro.domain.SelfIntroStatus;
import com.jobflow.selfintro.infrastructure.ProjectAttachmentJpaRepository;
import com.jobflow.selfintro.infrastructure.ProjectSelfIntroJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SelfIntroService {

    private static final int MAX_CONTENT_LENGTH = 100_000;

    private final ProjectSelfIntroJpaRepository introRepository;
    private final ProjectAttachmentJpaRepository attachmentRepository;
    private final ProjectQueryPort projectQueryPort;
    private final AiAvailabilityQuery aiAvailabilityQuery;
    private final ActiveAiTaskQuery activeAiTaskQuery;
    private final AiTaskInterruptionPort aiTaskInterruptionPort;
    private final AiTaskService aiTaskService;
    private final SelfIntroContextBuilder contextBuilder;
    private final AiInvocationService aiInvocationService;
    private final SelfIntroDraftCompletionService completionService;
    private final Clock clock;
    private final Set<Long> rewriteLocks = ConcurrentHashMap.newKeySet();

    public SelfIntroService(ProjectSelfIntroJpaRepository introRepository,
            ProjectAttachmentJpaRepository attachmentRepository, ProjectQueryPort projectQueryPort,
            AiAvailabilityQuery aiAvailabilityQuery, ActiveAiTaskQuery activeAiTaskQuery,
            AiTaskInterruptionPort aiTaskInterruptionPort, AiTaskService aiTaskService,
            SelfIntroContextBuilder contextBuilder, AiInvocationService aiInvocationService,
            SelfIntroDraftCompletionService completionService, Clock clock) {
        this.introRepository = introRepository;
        this.attachmentRepository = attachmentRepository;
        this.projectQueryPort = projectQueryPort;
        this.aiAvailabilityQuery = aiAvailabilityQuery;
        this.activeAiTaskQuery = activeAiTaskQuery;
        this.aiTaskInterruptionPort = aiTaskInterruptionPort;
        this.aiTaskService = aiTaskService;
        this.contextBuilder = contextBuilder;
        this.aiInvocationService = aiInvocationService;
        this.completionService = completionService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public SelfIntroResponse get(long projectId) {
        requireProject(projectId);
        return buildResponse(projectId);
    }

    @Transactional
    public SelfIntroResponse saveFinal(long projectId, String content) {
        requireProject(projectId);
        validateContent(content);
        ProjectSelfIntro intro = introRepository.findByProjectId(projectId)
                .orElseGet(() -> ProjectSelfIntro.create(projectId, SelfIntroStatus.NONE));
        intro.setFinalContent(content);
        introRepository.save(intro);
        projectQueryPort.touch(projectId);
        return buildResponse(projectId);
    }

    @Transactional
    public SelfIntroResponse savePending(long projectId, String content) {
        requireProject(projectId);
        ProjectSelfIntro intro = requirePending(projectId);
        if (activeAiTaskQuery.hasActiveTask(projectId, AiTask.TYPE_SELF_INTRO_INITIAL)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        validateContent(content);
        intro.setPendingContent(content);
        introRepository.save(intro);
        projectQueryPort.touch(projectId);
        return buildResponse(projectId);
    }

    @Transactional
    public SelfIntroResponse adoptPending(long projectId) {
        requireProject(projectId);
        ProjectSelfIntro intro = requirePending(projectId);
        aiTaskInterruptionPort.interruptActiveTasks(projectId, AiTask.TYPE_SELF_INTRO_INITIAL);
        intro.adoptPending();
        introRepository.save(intro);
        projectQueryPort.touch(projectId);
        return buildResponse(projectId);
    }

    @Transactional
    public SelfIntroResponse discardPending(long projectId) {
        requireProject(projectId);
        ProjectSelfIntro intro = requirePending(projectId);
        aiTaskInterruptionPort.interruptActiveTasks(projectId, AiTask.TYPE_SELF_INTRO_INITIAL);
        intro.discardPending();
        introRepository.save(intro);
        projectQueryPort.touch(projectId);
        return buildResponse(projectId);
    }

    @Transactional
    public AiTask requestInitialDraft(long projectId, boolean overwritePending) {
        requireProject(projectId);
        ProjectSelfIntro intro = introRepository.findByProjectId(projectId).orElse(null);
        if (intro != null && intro.hasFinal()) {
            throw new BusinessException(ErrorCode.SELF_INTRO_FINAL_EXISTS);
        }
        if (intro != null && intro.hasPending() && !overwritePending) {
            throw new BusinessException(ErrorCode.PENDING_OVERWRITE_CONFIRMATION_REQUIRED);
        }
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        if (activeAiTaskQuery.hasActiveTask(projectId, AiTask.TYPE_SELF_INTRO_INITIAL)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }

        if (intro == null) {
            intro = introRepository.save(ProjectSelfIntro.create(projectId, SelfIntroStatus.NONE));
        }
        AiTask task = aiTaskService.createProjectTask(AiTask.TYPE_SELF_INTRO_INITIAL, projectId);
        intro.markGenerating();
        introRepository.save(intro);
        projectQueryPort.touch(projectId);
        return task;
    }

    /**
     * 同步改写：外部 AI 调用不放在数据库事务中。
     */
    public SelfIntroResponse rewrite(long projectId, boolean overwritePending) {
        requireProject(projectId);
        ProjectSelfIntro intro = introRepository.findByProjectId(projectId)
                .filter(ProjectSelfIntro::hasFinal)
                .orElseThrow(() -> new BusinessException(ErrorCode.SELF_INTRO_FINAL_REQUIRED));
        if (intro.hasPending() && !overwritePending) {
            throw new BusinessException(ErrorCode.PENDING_OVERWRITE_CONFIRMATION_REQUIRED);
        }
        if (!aiAvailabilityQuery.isConfigured()) {
            throw new BusinessException(ErrorCode.AI_NOT_CONFIGURED);
        }
        if (activeAiTaskQuery.hasActiveTask(projectId, AiTask.TYPE_SELF_INTRO_INITIAL)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        if (!rewriteLocks.add(projectId)) {
            throw new BusinessException(ErrorCode.AI_TASK_ALREADY_RUNNING);
        }
        try {
            AiPrompt prompt = contextBuilder.buildRewrite(projectId, intro.getFinalContent());
            String result;
            try {
                result = aiInvocationService.invoke(prompt);
            }
            catch (RuntimeException ex) {
                completionService.markFailed(projectId);
                throw ex;
            }
            completionService.applyRewrite(projectId, prompt.userPrompt(), result);
            return get(projectId);
        }
        finally {
            rewriteLocks.remove(projectId);
        }
    }

    @Transactional
    public void initialize(long projectId) {
        if (introRepository.existsByProjectId(projectId)) {
            return;
        }
        String status = aiAvailabilityQuery.isConfigured()
                ? SelfIntroStatus.NONE
                : SelfIntroStatus.NOT_GENERATED;
        introRepository.save(ProjectSelfIntro.create(projectId, status));
    }

    @Transactional
    public Long triggerInitialDraft(long projectId) {
        if (!aiAvailabilityQuery.isConfigured()) {
            return null;
        }
        ProjectSelfIntro intro = introRepository.findByProjectId(projectId)
                .orElseGet(() -> introRepository.save(
                        ProjectSelfIntro.create(projectId, SelfIntroStatus.NONE)));
        if (intro.hasFinal() || intro.hasPending()) {
            return null;
        }
        if (activeAiTaskQuery.hasActiveTask(projectId, AiTask.TYPE_SELF_INTRO_INITIAL)) {
            return null;
        }
        AiTask task = aiTaskService.createProjectTask(AiTask.TYPE_SELF_INTRO_INITIAL, projectId);
        intro.markGenerating();
        introRepository.save(intro);
        return task.getId();
    }

    private SelfIntroResponse buildResponse(long projectId) {
        ProjectSelfIntro intro = introRepository.findByProjectId(projectId).orElse(null);
        List<ProjectAttachment> attachments =
                attachmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        Long draftTaskId = aiTaskService
                .findLatestTaskId(projectId, AiTask.TYPE_SELF_INTRO_INITIAL)
                .orElse(null);
        var updatedAt = projectQueryPort.updatedAt(projectId).orElse(null);
        return SelfIntroApiMapper.toSelfIntro(projectId, intro, draftTaskId, updatedAt, attachments);
    }

    private ProjectSelfIntro requirePending(long projectId) {
        ProjectSelfIntro intro = introRepository.findByProjectId(projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SELF_INTRO_PENDING_NOT_FOUND));
        if (!intro.hasPending()) {
            throw new BusinessException(ErrorCode.SELF_INTRO_PENDING_NOT_FOUND);
        }
        return intro;
    }

    private void requireProject(long projectId) {
        if (!projectQueryPort.exists(projectId)) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
    }

    private void validateContent(String content) {
        if (content == null || content.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "内容不能为空");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "内容长度不能超过 " + MAX_CONTENT_LENGTH + " 个字符");
        }
    }
}
