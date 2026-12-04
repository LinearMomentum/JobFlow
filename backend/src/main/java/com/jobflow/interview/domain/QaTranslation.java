package com.jobflow.interview.domain;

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
@Table(name = "qa_translation")
@EntityListeners(AuditingEntityListener.class)
public class QaTranslation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "qa_item_id", nullable = false)
    private Long qaItemId;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "jp_question_text", nullable = false)
    private String jpQuestionText;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "jp_answer_text", nullable = false)
    private String jpAnswerText;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected QaTranslation() {
    }

    public static QaTranslation create(long qaItemId, String jpQuestionText,
            String jpAnswerText) {
        QaTranslation translation = new QaTranslation();
        translation.qaItemId = qaItemId;
        translation.jpQuestionText = jpQuestionText;
        translation.jpAnswerText = jpAnswerText;
        return translation;
    }

    public void update(String jpQuestionText, String jpAnswerText) {
        this.jpQuestionText = jpQuestionText;
        this.jpAnswerText = jpAnswerText;
    }

    public Long getId() {
        return id;
    }

    public Long getQaItemId() {
        return qaItemId;
    }

    public String getJpQuestionText() {
        return jpQuestionText;
    }

    public String getJpAnswerText() {
        return jpAnswerText;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
