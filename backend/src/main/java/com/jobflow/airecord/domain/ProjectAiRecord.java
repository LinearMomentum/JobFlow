package com.jobflow.airecord.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "project_ai_record")
@EntityListeners(AuditingEntityListener.class)
public class ProjectAiRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "scene_type", nullable = false, length = 40)
    private String sceneType;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "trigger_text", nullable = false)
    private String triggerText;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "result_text", nullable = false)
    private String resultText;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ProjectAiRecord() {
    }

    public static ProjectAiRecord create(long projectId, String sceneType, String triggerText,
            String resultText) {
        ProjectAiRecord record = new ProjectAiRecord();
        record.projectId = projectId;
        record.sceneType = sceneType;
        record.triggerText = triggerText;
        record.resultText = resultText;
        return record;
    }

    public Long getId() {
        return id;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getSceneType() {
        return sceneType;
    }

    public String getTriggerText() {
        return triggerText;
    }

    public String getResultText() {
        return resultText;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
