package com.jobflow.questionbank.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 题库练习会话：开始练习时创建，用户手动结束；空会话不进入历史与统计。
 */
@Entity
@Table(name = "practice_session")
@EntityListeners(AuditingEntityListener.class)
public class PracticeSession {

    public static final String STATUS_IN_PROGRESS = "in_progress";
    public static final String STATUS_COMPLETED = "completed";

    public static final String MODE_RANDOM = "random";
    public static final String MODE_CATEGORY = "category";
    public static final String MODE_WRONG = "wrong";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_code", nullable = false, length = 16)
    private String examCode;

    @Column(name = "mode", nullable = false, length = 16)
    private String mode;

    @Column(name = "category", length = 100)
    private String category;

    @Column(name = "requested_limit", nullable = false)
    private int requestedLimit;

    @Column(name = "question_count", nullable = false)
    private int questionCount;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @CreatedDate
    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    protected PracticeSession() {
    }

    public static PracticeSession create(String examCode, String mode, String category,
            int requestedLimit, int questionCount) {
        PracticeSession session = new PracticeSession();
        session.examCode = examCode;
        session.mode = mode;
        session.category = category;
        session.requestedLimit = requestedLimit;
        session.questionCount = questionCount;
        session.status = STATUS_IN_PROGRESS;
        return session;
    }

    /**
     * 结束会话；已结束会话保持不变，便于接口幂等。
     */
    public boolean end(Instant endedAt) {
        if (STATUS_COMPLETED.equals(status)) {
            return false;
        }
        this.status = STATUS_COMPLETED;
        this.endedAt = endedAt;
        return true;
    }

    public Long getId() {
        return id;
    }

    public String getExamCode() {
        return examCode;
    }

    public String getMode() {
        return mode;
    }

    public String getCategory() {
        return category;
    }

    public int getRequestedLimit() {
        return requestedLimit;
    }

    public int getQuestionCount() {
        return questionCount;
    }

    public String getStatus() {
        return status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }
}
