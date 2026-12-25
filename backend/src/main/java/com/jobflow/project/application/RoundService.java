package com.jobflow.project.application;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.RoundProgressQuery;
import com.jobflow.common.query.RoundScopedDataCleaner;
import com.jobflow.common.web.FieldErrorDetail;
import com.jobflow.project.domain.Project;
import com.jobflow.project.domain.ProjectRound;
import com.jobflow.project.domain.ProjectRoundRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoundService {

    private static final String[] DEFAULT_ROUND_NAMES = {"第一轮", "第二轮", "第三轮"};
    private static final int MAX_ROUNDS = 3;
    private static final int MAX_NAME_LENGTH = 50;
    private static final int MAX_DURATION_MINUTES = 1440;

    private final ProjectService projectService;
    private final ProjectRoundRepository roundRepository;
    private final RoundProgressResolver roundProgressResolver;
    private final List<RoundScopedDataCleaner> roundScopedDataCleaners;

    public RoundService(ProjectService projectService,
            ProjectRoundRepository roundRepository,
            RoundProgressResolver roundProgressResolver,
            List<RoundScopedDataCleaner> roundScopedDataCleaners) {
        this.projectService = projectService;
        this.roundRepository = roundRepository;
        this.roundProgressResolver = roundProgressResolver;
        this.roundScopedDataCleaners = roundScopedDataCleaners;
    }

    @Transactional(readOnly = true)
    public List<RoundView> list(long projectId) {
        projectService.requireProject(projectId);
        List<ProjectRound> rounds = roundRepository.findByProjectIdOrderByRoundNoAsc(projectId);
        Map<Long, RoundProgressQuery.RoundProgress> progress = roundProgressResolver.load(rounds);
        return rounds.stream()
                .map(round -> toRoundView(round, roundProgressResolver.resolve(progress, round)))
                .toList();
    }

    @Transactional(readOnly = true)
    public RoundView get(long projectId, long roundId) {
        projectService.requireProject(projectId);
        ProjectRound round = requireRound(projectId, roundId);
        Map<Long, RoundProgressQuery.RoundProgress> progress =
                roundProgressResolver.load(List.of(round));
        return toRoundView(round, roundProgressResolver.resolve(progress, round));
    }

    @Transactional
    public RoundView create(long projectId, RoundCommand command) {
        Project project = projectService.requireProject(projectId);
        List<ProjectRound> rounds = roundRepository.findByProjectIdOrderByRoundNoAsc(projectId);
        if (rounds.size() >= MAX_ROUNDS) {
            throw new BusinessException(ErrorCode.ROUND_LIMIT_REACHED);
        }

        short roundNo = nextRoundNo(rounds);
        String name = trimToNull(command.name());
        if (name == null) {
            name = DEFAULT_ROUND_NAMES[roundNo - 1];
        }

        List<FieldErrorDetail> details = new ArrayList<>();
        validateRound(details, name, command.interviewDate(), command.plannedDurationMinutes());
        throwIfInvalid(details);

        ProjectRound round = ProjectRound.create(projectId, roundNo, name,
                command.interviewDate(), command.plannedDurationMinutes());
        round.setInterviewTime(command.interviewTime());
        round.setInterviewUrl(command.interviewUrl());
        ProjectRound saved = roundRepository.save(round);
        projectService.touchProject(project);
        return new RoundView(saved, 0, false);
    }

    @Transactional
    public RoundView update(long projectId, long roundId, RoundPatch patch) {
        Project project = projectService.requireProject(projectId);
        ProjectRound round = requireRound(projectId, roundId);

        List<FieldErrorDetail> details = new ArrayList<>();
        applyPatch(round, patch.fields(), details);
        validateRound(details, round.getName(), round.getInterviewDate(),
                round.getPlannedDurationMinutes());
        throwIfInvalid(details);

        ProjectRound saved = roundRepository.save(round);
        projectService.touchProject(project);

        Map<Long, RoundProgressQuery.RoundProgress> progress =
                roundProgressResolver.load(List.of(saved));
        return toRoundView(saved, roundProgressResolver.resolve(progress, saved));
    }

    @Transactional
    public long delete(long projectId, long roundId) {
        Project project = projectService.requireProject(projectId);
        ProjectRound round = requireRound(projectId, roundId);
        for (RoundScopedDataCleaner cleaner : roundScopedDataCleaners) {
            cleaner.deleteByRoundId(roundId);
        }
        roundRepository.delete(round);
        projectService.touchProject(project);
        return roundId;
    }

    private ProjectRound requireRound(long projectId, long roundId) {
        return roundRepository.findByIdAndProjectId(roundId, projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROUND_NOT_FOUND));
    }

    private short nextRoundNo(List<ProjectRound> rounds) {
        Set<Short> used = new HashSet<>();
        for (ProjectRound round : rounds) {
            used.add(round.getRoundNo());
        }
        short candidate = 1;
        while (used.contains(candidate)) {
            candidate++;
        }
        return candidate;
    }

    private void applyPatch(ProjectRound round, Map<String, Object> fields,
            List<FieldErrorDetail> details) {
        if (fields.containsKey("name")) {
            Object value = fields.get("name");
            if (!(value instanceof String text) || text.isBlank()) {
                details.add(new FieldErrorDetail("name", "不能为空"));
            } else {
                round.setName(text.trim());
            }
        }
        if (fields.containsKey("interviewUrl")) {
            round.setInterviewUrl((String) fields.get("interviewUrl"));
        }
        if (fields.containsKey("interviewTime")) {
            round.setInterviewTime((LocalTime) fields.get("interviewTime"));
        }
        if (fields.containsKey("interviewDate")) {
            Object value = fields.get("interviewDate");
            if (value instanceof LocalDate date) {
                round.setInterviewDate(date);
            } else {
                details.add(new FieldErrorDetail("interviewDate", "不能为空且格式必须为 YYYY-MM-DD"));
            }
        }
        if (fields.containsKey("plannedDurationMinutes")) {
            Object value = fields.get("plannedDurationMinutes");
            if (value instanceof Integer duration) {
                round.setPlannedDurationMinutes(duration);
            } else {
                details.add(new FieldErrorDetail("plannedDurationMinutes", "必须为整数分钟"));
            }
        }
    }

    private void validateRound(List<FieldErrorDetail> details, String name, LocalDate interviewDate,
            Integer plannedDurationMinutes) {
        if (name == null || name.isBlank()) {
            details.add(new FieldErrorDetail("name", "不能为空"));
        } else if (name.length() > MAX_NAME_LENGTH) {
            details.add(new FieldErrorDetail("name", "长度不能超过 " + MAX_NAME_LENGTH + " 个字符"));
        }
        if (interviewDate == null) {
            details.add(new FieldErrorDetail("interviewDate", "不能为空"));
        }
        if (plannedDurationMinutes == null
                || plannedDurationMinutes < 1
                || plannedDurationMinutes > MAX_DURATION_MINUTES) {
            details.add(new FieldErrorDetail("plannedDurationMinutes",
                    "必须为 1–" + MAX_DURATION_MINUTES + " 分钟"));
        }
    }

    private void throwIfInvalid(List<FieldErrorDetail> details) {
        if (!details.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "轮次信息校验失败", details);
        }
    }

    private RoundView toRoundView(ProjectRound round, RoundProgressQuery.RoundProgress progress) {
        return new RoundView(round, progress.qaCount(), progress.hasReview());
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
