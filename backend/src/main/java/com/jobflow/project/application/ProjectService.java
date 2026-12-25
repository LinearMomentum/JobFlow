package com.jobflow.project.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.AiRecordSummaryQuery;
import com.jobflow.common.query.ProjectScopedDataCleaner;
import com.jobflow.common.query.RoundProgressQuery;
import com.jobflow.common.query.RoundScopedDataCleaner;
import com.jobflow.common.query.SelfIntroInitialDraftTrigger;
import com.jobflow.common.query.SelfIntroInitializer;
import com.jobflow.common.query.SelfIntroSummaryQuery;
import com.jobflow.common.web.FieldErrorDetail;
import com.jobflow.project.domain.Project;
import com.jobflow.project.domain.ProjectListRow;
import com.jobflow.project.domain.ProjectRepository;
import com.jobflow.project.domain.ProjectRound;
import com.jobflow.project.domain.ProjectRoundRepository;
import com.jobflow.project.domain.ProjectType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

    private static final Logger log = LoggerFactory.getLogger(ProjectService.class);

    private static final int MAX_COMPANY_NAME = 200;
    private static final int MAX_APPLICATION_PLATFORM = 100;
    private static final int MAX_COMPANY_NATURE = 100;
    private static final int MAX_COMPANY_ADDRESS = 300;
    private static final int MAX_TITLE = 200;
    private static final int MAX_LONG_TEXT = 100_000;

    private final ProjectRepository projectRepository;
    private final ProjectRoundRepository roundRepository;
    private final RoundProgressResolver roundProgressResolver;
    private final ObjectProvider<SelfIntroSummaryQuery> selfIntroSummaryQueryProvider;
    private final ObjectProvider<AiRecordSummaryQuery> aiRecordSummaryQueryProvider;
    private final ObjectProvider<SelfIntroInitializer> selfIntroInitializerProvider;
    private final ObjectProvider<SelfIntroInitialDraftTrigger> selfIntroTriggerProvider;
    private final List<ProjectScopedDataCleaner> projectScopedDataCleaners;
    private final List<RoundScopedDataCleaner> roundScopedDataCleaners;
    private final Clock clock;

    public ProjectService(ProjectRepository projectRepository,
            ProjectRoundRepository roundRepository,
            RoundProgressResolver roundProgressResolver,
            ObjectProvider<SelfIntroSummaryQuery> selfIntroSummaryQueryProvider,
            ObjectProvider<AiRecordSummaryQuery> aiRecordSummaryQueryProvider,
            ObjectProvider<SelfIntroInitializer> selfIntroInitializerProvider,
            ObjectProvider<SelfIntroInitialDraftTrigger> selfIntroTriggerProvider,
            List<ProjectScopedDataCleaner> projectScopedDataCleaners,
            List<RoundScopedDataCleaner> roundScopedDataCleaners,
            Clock clock) {
        this.projectRepository = projectRepository;
        this.roundRepository = roundRepository;
        this.roundProgressResolver = roundProgressResolver;
        this.selfIntroSummaryQueryProvider = selfIntroSummaryQueryProvider;
        this.aiRecordSummaryQueryProvider = aiRecordSummaryQueryProvider;
        this.selfIntroInitializerProvider = selfIntroInitializerProvider;
        this.selfIntroTriggerProvider = selfIntroTriggerProvider;
        this.projectScopedDataCleaners = projectScopedDataCleaners;
        this.roundScopedDataCleaners = roundScopedDataCleaners;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<ProjectListEntry> list(String keyword, String type, int page, int pageSize) {
        String normalizedKeyword = trimToNull(keyword);
        String normalizedType = normalizeTypeFilter(type);
        Pageable pageable = PageRequest.of(page - 1, pageSize);
        Page<ProjectListRow> rows = projectRepository.search(normalizedKeyword, normalizedType,
                pageable);
        List<Long> projectIds = rows.getContent().stream().map(ProjectListRow::id).toList();
        Map<Long, Project> projects = projectRepository.findByIds(projectIds).stream()
                .collect(Collectors.toMap(Project::getId, project -> project));
        Map<Long, Long> roundCounts = roundRepository.countByProjectIds(projectIds);
        return rows.map(row -> new ProjectListEntry(projects.get(row.id()),
                roundCounts.getOrDefault(row.id(), 0L), row.nextInterviewDate(), row.nextInterviewTime()));
    }

    @Transactional(readOnly = true)
    public ProjectView get(long projectId) {
        Project project = requireProject(projectId);
        return new ProjectView(project, roundRepository.countByProjectId(projectId));
    }

    @Transactional
    public CreateProjectResult create(ProjectCommand command) {
        Project project = Project.create(
                trimToNull(command.projectType()),
                trimToNull(command.companyName()),
                trimToNull(command.applicationPlatform()),
                trimToNull(command.companyNature()),
                trimToNull(command.companyAddress()),
                trimToNull(command.companyScope()),
                trimToNull(command.jobTitle()),
                trimToNull(command.jobDescription()),
                trimToNull(command.caseTitle()),
                trimToNull(command.caseDescription()));
        validateProject(project);
        Project saved = projectRepository.save(project);

        SelfIntroInitializer initializer = selfIntroInitializerProvider.getIfAvailable();
        if (initializer != null) {
            initializer.initialize(saved.getId());
        }

        Long draftTaskId = null;
        if (projectRepository.count() > 1) {
            SelfIntroInitialDraftTrigger trigger = selfIntroTriggerProvider.getIfAvailable();
            if (trigger != null) {
                try {
                    draftTaskId = trigger.triggerInitialDraft(saved.getId());
                }
                catch (RuntimeException ex) {
                    log.warn("Failed to trigger self-intro initial draft for project {}: {}",
                            saved.getId(), ex.getMessage());
                }
            }
        }
        return new CreateProjectResult(saved, 0L, draftTaskId);
    }

    @Transactional
    public ProjectView update(long projectId, ProjectPatch patch) {
        Project project = requireProject(projectId);
        applyPatch(project, patch.fields());
        validateProject(project);
        Project saved = projectRepository.save(project);
        return new ProjectView(saved, roundRepository.countByProjectId(projectId));
    }

    @Transactional
    public long delete(long projectId) {
        Project project = requireProject(projectId);
        for (ProjectScopedDataCleaner cleaner : projectScopedDataCleaners) {
            cleaner.deleteByProjectId(projectId);
        }
        for (ProjectRound round : roundRepository.findByProjectIdOrderByRoundNoAsc(projectId)) {
            for (RoundScopedDataCleaner cleaner : roundScopedDataCleaners) {
                cleaner.deleteByRoundId(round.getId());
            }
            roundRepository.delete(round);
        }
        projectRepository.delete(project);
        return projectId;
    }

    @Transactional(readOnly = true)
    public ProjectOverviewView overview(long projectId) {
        Project project = requireProject(projectId);
        List<ProjectRound> rounds = roundRepository.findByProjectIdOrderByRoundNoAsc(projectId);
        Map<Long, RoundProgressQuery.RoundProgress> progress = roundProgressResolver.load(rounds);
        List<RoundView> roundViews = rounds.stream()
                .map(round -> toRoundView(round, roundProgressResolver.resolve(progress, round)))
                .toList();

        SelfIntroSummaryQuery selfIntroQuery = selfIntroSummaryQueryProvider.getIfAvailable();
        SelfIntroSummaryQuery.SelfIntroSummary selfIntro = selfIntroQuery == null
                ? SelfIntroSummaryQuery.SelfIntroSummary.none()
                : selfIntroQuery.findSummary(projectId);

        AiRecordSummaryQuery aiRecordQuery = aiRecordSummaryQueryProvider.getIfAvailable();
        AiRecordSummaryQuery.AiRecordSummary aiRecord = aiRecordQuery == null
                ? AiRecordSummaryQuery.AiRecordSummary.empty()
                : aiRecordQuery.findSummary(projectId);

        return new ProjectOverviewView(project, rounds.size(), roundViews, selfIntro, aiRecord);
    }

    Project requireProject(long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROJECT_NOT_FOUND));
    }

    void touchProject(Project project) {
        project.touch(clock.instant());
        projectRepository.save(project);
    }

    private RoundView toRoundView(ProjectRound round, RoundProgressQuery.RoundProgress progress) {
        return new RoundView(round, progress.qaCount(), progress.hasReview());
    }

    private void applyPatch(Project project, Map<String, String> fields) {
        if (fields.containsKey("projectType")) {
            project.setProjectType(trimToNull(fields.get("projectType")));
        }
        if (fields.containsKey("companyName")) {
            project.setCompanyName(trimToNull(fields.get("companyName")));
        }
        if (fields.containsKey("applicationPlatform")) {
            project.setApplicationPlatform(trimToNull(fields.get("applicationPlatform")));
        }
        if (fields.containsKey("companyNature")) {
            project.setCompanyNature(trimToNull(fields.get("companyNature")));
        }
        if (fields.containsKey("companyAddress")) {
            project.setCompanyAddress(trimToNull(fields.get("companyAddress")));
        }
        if (fields.containsKey("companyScope")) {
            project.setCompanyScope(trimToNull(fields.get("companyScope")));
        }
        if (fields.containsKey("jobTitle")) {
            project.setJobTitle(trimToNull(fields.get("jobTitle")));
        }
        if (fields.containsKey("jobDescription")) {
            project.setJobDescription(trimToNull(fields.get("jobDescription")));
        }
        if (fields.containsKey("caseTitle")) {
            project.setCaseTitle(trimToNull(fields.get("caseTitle")));
        }
        if (fields.containsKey("caseDescription")) {
            project.setCaseDescription(trimToNull(fields.get("caseDescription")));
        }
    }

    private void validateProject(Project project) {
        List<FieldErrorDetail> details = new ArrayList<>();
        String type = project.getProjectType();
        if (type == null || !ProjectType.isSupported(type)) {
            details.add(new FieldErrorDetail("projectType",
                    "项目类型必须为 company_interview 或 case_interview"));
        }
        checkText(details, "companyName", project.getCompanyName(), MAX_COMPANY_NAME, true);
        checkText(details, "applicationPlatform", project.getApplicationPlatform(), MAX_APPLICATION_PLATFORM, false);
        checkText(details, "companyNature", project.getCompanyNature(), MAX_COMPANY_NATURE, false);
        checkText(details, "companyAddress", project.getCompanyAddress(), MAX_COMPANY_ADDRESS, false);
        checkText(details, "companyScope", project.getCompanyScope(), MAX_LONG_TEXT, false);
        checkText(details, "jobTitle", project.getJobTitle(), MAX_TITLE,
                ProjectType.COMPANY_INTERVIEW.value().equals(type));
        checkText(details, "jobDescription", project.getJobDescription(), MAX_LONG_TEXT,
                ProjectType.COMPANY_INTERVIEW.value().equals(type));
        checkText(details, "caseTitle", project.getCaseTitle(), MAX_TITLE,
                ProjectType.CASE_INTERVIEW.value().equals(type));
        checkText(details, "caseDescription", project.getCaseDescription(), MAX_LONG_TEXT,
                ProjectType.CASE_INTERVIEW.value().equals(type));
        if (!details.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "项目信息校验失败", details);
        }
    }

    private void checkText(List<FieldErrorDetail> details, String field, String value, int maxLength,
            boolean required) {
        if (value == null || value.isBlank()) {
            if (required) {
                details.add(new FieldErrorDetail(field, "不能为空"));
            }
            return;
        }
        if (value.length() > maxLength) {
            details.add(new FieldErrorDetail(field, "长度不能超过 " + maxLength + " 个字符"));
        }
    }

    private String normalizeTypeFilter(String type) {
        if (type == null || type.isBlank() || "all".equals(type)) {
            return null;
        }
        if (!ProjectType.isSupported(type)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "项目类型筛选不合法",
                    List.of(new FieldErrorDetail("type", "必须为 all / company_interview / case_interview")));
        }
        return type;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
