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
 * 练习逐题作答记录；同一会话同一题只记录一次。
 */
@Entity
@Table(name = "practice_answer")
@EntityListeners(AuditingEntityListener.class)
public class PracticeAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "selected_answer", nullable = false, length = 1)
    private String selectedAnswer;

    @Column(name = "correct", nullable = false)
    private boolean correct;

    @CreatedDate
    @Column(name = "answered_at", nullable = false, updatable = false)
    private Instant answeredAt;

    protected PracticeAnswer() {
    }

    public static PracticeAnswer create(long sessionId, long questionId, String selectedAnswer,
            boolean correct) {
        PracticeAnswer answer = new PracticeAnswer();
        answer.sessionId = sessionId;
        answer.questionId = questionId;
        answer.selectedAnswer = selectedAnswer;
        answer.correct = correct;
        return answer;
    }

    public Long getId() {
        return id;
    }

    public Long getSessionId() {
        return sessionId;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public String getSelectedAnswer() {
        return selectedAnswer;
    }

    public boolean isCorrect() {
        return correct;
    }

    public Instant getAnsweredAt() {
        return answeredAt;
    }
}
