package com.jobflow.questionbank.domain;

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

/**
 * 题库共用材料：同一资格下 passage_key 唯一，多道小题可共用。
 */
@Entity
@Table(name = "question_passage")
@EntityListeners(AuditingEntityListener.class)
public class QuestionPassage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_code", nullable = false, length = 16)
    private String examCode;

    @Column(name = "passage_key", nullable = false, length = 100)
    private String passageKey;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "passage_text")
    private String passageText;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "passage_image_urls")
    private String passageImageUrls;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected QuestionPassage() {
    }

    public static QuestionPassage create(String examCode, String passageKey, String passageText,
            String passageImageUrls) {
        QuestionPassage passage = new QuestionPassage();
        passage.examCode = examCode;
        passage.passageKey = passageKey;
        passage.passageText = passageText;
        passage.passageImageUrls = passageImageUrls;
        return passage;
    }

    /**
     * 重新导入时以 CSV 材料覆盖旧材料；返回是否发生变化，避免无意义写库。
     */
    public boolean updateMaterial(String passageText, String passageImageUrls) {
        if (equalsNullable(this.passageText, passageText)
                && equalsNullable(this.passageImageUrls, passageImageUrls)) {
            return false;
        }
        this.passageText = passageText;
        this.passageImageUrls = passageImageUrls;
        return true;
    }

    private static boolean equalsNullable(String left, String right) {
        return left == null ? right == null : left.equals(right);
    }

    public Long getId() {
        return id;
    }

    public String getExamCode() {
        return examCode;
    }

    public String getPassageKey() {
        return passageKey;
    }

    public String getPassageText() {
        return passageText;
    }

    public String getPassageImageUrls() {
        return passageImageUrls;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
