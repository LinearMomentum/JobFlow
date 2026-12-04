package com.jobflow.mock.domain;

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
@Table(name = "mock_feedback")
@EntityListeners(AuditingEntityListener.class)
public class MockFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "mock_session_id", nullable = false)
    private Long mockSessionId;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "content", nullable = false)
    private String content;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MockFeedback() {
    }

    public static MockFeedback create(long mockSessionId, String content, Instant generatedAt) {
        MockFeedback feedback = new MockFeedback();
        feedback.mockSessionId = mockSessionId;
        feedback.content = content;
        feedback.generatedAt = generatedAt;
        return feedback;
    }

    public void regenerate(String content, Instant generatedAt) {
        this.content = content;
        this.generatedAt = generatedAt;
    }

    public void updateContent(String content) {
        this.content = content;
    }

    public Long getId() {
        return id;
    }

    public Long getMockSessionId() {
        return mockSessionId;
    }

    public String getContent() {
        return content;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
