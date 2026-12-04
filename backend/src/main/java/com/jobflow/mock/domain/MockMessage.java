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
@Table(name = "mock_message")
@EntityListeners(AuditingEntityListener.class)
public class MockMessage {

    public static final String TYPE_QUESTION = "question";
    public static final String TYPE_ANSWER = "answer";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "mock_session_id", nullable = false)
    private Long mockSessionId;

    @Column(name = "message_type", nullable = false, length = 16)
    private String messageType;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "content", nullable = false)
    private String content;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "translated_text")
    private String translatedText;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MockMessage() {
    }

    public static MockMessage question(long mockSessionId, int sortOrder, String content) {
        return create(mockSessionId, TYPE_QUESTION, sortOrder, content);
    }

    public static MockMessage answer(long mockSessionId, int sortOrder, String content) {
        return create(mockSessionId, TYPE_ANSWER, sortOrder, content);
    }

    private static MockMessage create(long mockSessionId, String messageType, int sortOrder,
            String content) {
        MockMessage message = new MockMessage();
        message.mockSessionId = mockSessionId;
        message.messageType = messageType;
        message.sortOrder = sortOrder;
        message.content = content;
        return message;
    }

    public boolean isQuestion() {
        return TYPE_QUESTION.equals(messageType);
    }

    public boolean isAnswer() {
        return TYPE_ANSWER.equals(messageType);
    }

    public void updateTranslation(String translatedText) {
        this.translatedText = translatedText;
    }

    public Long getId() {
        return id;
    }

    public Long getMockSessionId() {
        return mockSessionId;
    }

    public String getMessageType() {
        return messageType;
    }

    public String getContent() {
        return content;
    }

    public String getTranslatedText() {
        return translatedText;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
