package com.jobflow.selfintro.domain;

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
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "project_self_intro")
@EntityListeners(AuditingEntityListener.class)
public class ProjectSelfIntro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "final_content")
    private String finalContent;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "pending_content")
    private String pendingContent;

    @Column(name = "pending_source", length = 16)
    private String pendingSource;

    @Column(name = "draft_status", nullable = false, length = 24)
    private String draftStatus;

    @Column(name = "pending_generated_at")
    private Instant pendingGeneratedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProjectSelfIntro() {
    }

    public static ProjectSelfIntro create(long projectId, String draftStatus) {
        ProjectSelfIntro intro = new ProjectSelfIntro();
        intro.projectId = projectId;
        intro.draftStatus = draftStatus;
        return intro;
    }

    public boolean hasFinal() {
        return finalContent != null && !finalContent.isBlank();
    }

    public boolean hasPending() {
        return pendingContent != null && !pendingContent.isBlank();
    }

    public void markGenerating() {
        this.draftStatus = SelfIntroStatus.GENERATING;
    }

    public void markFailed() {
        this.draftStatus = SelfIntroStatus.FAILED;
    }

    public void applyGenerated(String content, String source, Instant generatedAt) {
        this.pendingContent = content;
        this.pendingSource = source;
        this.pendingGeneratedAt = generatedAt;
        this.draftStatus = SelfIntroStatus.GENERATED;
    }

    public void adoptPending() {
        this.finalContent = this.pendingContent;
        this.pendingContent = null;
        this.pendingSource = null;
        this.pendingGeneratedAt = null;
        this.draftStatus = SelfIntroStatus.NONE;
    }

    public void discardPending() {
        this.pendingContent = null;
        this.pendingSource = null;
        this.pendingGeneratedAt = null;
        this.draftStatus = SelfIntroStatus.NONE;
    }

    public Long getId() {
        return id;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getFinalContent() {
        return finalContent;
    }

    public void setFinalContent(String finalContent) {
        this.finalContent = finalContent;
    }

    public String getPendingContent() {
        return pendingContent;
    }

    public void setPendingContent(String pendingContent) {
        this.pendingContent = pendingContent;
    }

    public String getPendingSource() {
        return pendingSource;
    }

    public String getDraftStatus() {
        return draftStatus;
    }

    public void setDraftStatus(String draftStatus) {
        this.draftStatus = draftStatus;
    }

    public Instant getPendingGeneratedAt() {
        return pendingGeneratedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
