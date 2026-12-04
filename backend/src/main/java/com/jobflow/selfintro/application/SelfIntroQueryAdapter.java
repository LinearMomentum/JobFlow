package com.jobflow.selfintro.application;

import java.util.List;

import com.jobflow.ai.application.AiTaskService;
import com.jobflow.ai.domain.AiTask;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.common.query.SelfIntroHistoryQuery;
import com.jobflow.common.query.SelfIntroSummaryQuery;
import com.jobflow.selfintro.domain.ProjectSelfIntro;
import com.jobflow.selfintro.infrastructure.ProjectSelfIntroJpaRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
public class SelfIntroQueryAdapter implements SelfIntroSummaryQuery, SelfIntroHistoryQuery {

    private final ProjectSelfIntroJpaRepository introRepository;
    private final AiTaskService aiTaskService;
    private final ProjectQueryPort projectQueryPort;

    public SelfIntroQueryAdapter(ProjectSelfIntroJpaRepository introRepository,
            AiTaskService aiTaskService, ProjectQueryPort projectQueryPort) {
        this.introRepository = introRepository;
        this.aiTaskService = aiTaskService;
        this.projectQueryPort = projectQueryPort;
    }

    @Override
    public SelfIntroSummary findSummary(long projectId) {
        ProjectSelfIntro intro = introRepository.findByProjectId(projectId).orElse(null);
        if (intro == null) {
            return SelfIntroSummary.none();
        }
        Long draftTaskId = aiTaskService
                .findLatestTaskId(projectId, AiTask.TYPE_SELF_INTRO_INITIAL)
                .orElse(null);
        return new SelfIntroSummary(intro.getDraftStatus(), intro.hasFinal(), intro.hasPending(),
                intro.getPendingGeneratedAt(), draftTaskId);
    }

    @Override
    public List<SelfIntroHistoryItem> findRecentExcludingProject(long excludeProjectId, int limit) {
        int size = Math.max(1, Math.min(limit, 20));
        return introRepository
                .findByProjectIdNotAndFinalContentIsNotNullOrderByUpdatedAtDesc(
                        excludeProjectId, PageRequest.of(0, size))
                .stream()
                .map(this::toHistoryItem)
                .toList();
    }

    private SelfIntroHistoryItem toHistoryItem(ProjectSelfIntro intro) {
        String projectName = projectQueryPort.findContext(intro.getProjectId())
                .map(ProjectQueryPort.ProjectContext::projectName)
                .orElse("项目 " + intro.getProjectId());
        return new SelfIntroHistoryItem(intro.getProjectId(), projectName,
                intro.getFinalContent(), intro.getUpdatedAt());
    }
}
