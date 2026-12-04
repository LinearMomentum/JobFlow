package com.jobflow.airecord.application;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.jobflow.airecord.domain.ProjectAiRecord;
import com.jobflow.airecord.infrastructure.ProjectAiRecordJpaRepository;
import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.ProjectQueryPort;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiRecordService {

    private static final Set<String> SCENE_TYPES = Set.of(
            "self_intro_initial", "self_intro_rewrite", "reverse_question_initial",
            "reverse_question_rewrite", "interview_review", "qa_translation");

    private final ProjectAiRecordJpaRepository recordRepository;
    private final ProjectQueryPort projectQueryPort;

    public AiRecordService(ProjectAiRecordJpaRepository recordRepository,
            ProjectQueryPort projectQueryPort) {
        this.recordRepository = recordRepository;
        this.projectQueryPort = projectQueryPort;
    }

    @Transactional(readOnly = true)
    public Page<ProjectAiRecord> list(long projectId, String sceneType, int page, int pageSize) {
        if (!projectQueryPort.exists(projectId)) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        String normalizedSceneType = sceneType == null || sceneType.isBlank() ? null : sceneType;
        if (normalizedSceneType != null && !SCENE_TYPES.contains(normalizedSceneType)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "sceneType 不合法");
        }
        Pageable pageable = PageRequest.of(page - 1, pageSize,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        if (normalizedSceneType == null) {
            return recordRepository.findByProjectId(projectId, pageable);
        }
        return recordRepository.findByProjectIdAndSceneType(projectId, normalizedSceneType,
                pageable);
    }

    @Transactional
    public void append(long projectId, String sceneType, String triggerText, String resultText) {
        if (triggerText == null || triggerText.isBlank() || resultText == null || resultText.isBlank()) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "AI 记录内容不能为空");
        }
        recordRepository.save(ProjectAiRecord.create(projectId, sceneType, triggerText, resultText));
    }

    @Transactional(readOnly = true)
    public Summary summary(long projectId) {
        long count = recordRepository.countByProjectId(projectId);
        Instant lastUpdatedAt = recordRepository.findTopByProjectIdOrderByCreatedAtDesc(projectId)
                .map(ProjectAiRecord::getCreatedAt)
                .orElse(null);
        return new Summary(lastUpdatedAt, count);
    }

    @Transactional(readOnly = true)
    public List<ProjectAiRecord> recentExcludingProject(long projectId, int limit) {
        int size = Math.max(1, Math.min(limit, 50));
        return recordRepository.findByProjectIdNotOrderByCreatedAtDesc(
                projectId, PageRequest.of(0, size));
    }

    @Transactional(readOnly = true)
    public List<ProjectAiRecord> recentByProject(long projectId, int limit) {
        int size = Math.max(1, Math.min(limit, 50));
        return recordRepository.findByProjectIdOrderByCreatedAtDesc(
                projectId, PageRequest.of(0, size));
    }

    @Transactional
    public void deleteByProjectId(long projectId) {
        recordRepository.deleteByProjectId(projectId);
    }

    public record Summary(Instant lastUpdatedAt, long count) {
    }
}
