package com.jobflow.questionbank.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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
@Table(name = "question")
@EntityListeners(AuditingEntityListener.class)
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_code", nullable = false, length = 16)
    private String examCode;

    @Column(name = "passage_id")
    private Long passageId;

    @Column(name = "source_section", length = 100)
    private String sourceSection;

    @Column(name = "source_year", length = 32)
    private String sourceYear;

    @Column(name = "source_question_no", length = 32)
    private String sourceQuestionNo;

    @Column(name = "category", length = 100)
    private String category;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "question_text", nullable = false)
    private String questionText;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_a", nullable = false)
    private String optionA;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_b", nullable = false)
    private String optionB;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_c", nullable = false)
    private String optionC;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_d", nullable = false)
    private String optionD;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_e")
    private String optionE;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_f")
    private String optionF;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_g")
    private String optionG;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_h")
    private String optionH;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_i")
    private String optionI;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "option_j")
    private String optionJ;

    @Column(name = "answer", nullable = false, length = 1)
    private String answer;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "explanation")
    private String explanation;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "ai_explanation")
    private String aiExplanation;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "image_urls")
    private String imageUrls;

    @Column(name = "source_url", length = 500)
    private String sourceUrl;

    @Column(name = "external_id", length = 100)
    private String externalId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Question() {
    }

    public static Question create(String examCode, Long passageId, String sourceSection,
            String sourceYear, String sourceQuestionNo, String category, String questionText,
            List<String> options, String answer, String explanation, String imageUrls,
            String sourceUrl, String externalId) {
        Question question = new Question();
        question.examCode = examCode;
        question.passageId = passageId;
        question.sourceSection = sourceSection;
        question.sourceYear = sourceYear;
        question.sourceQuestionNo = sourceQuestionNo;
        question.category = category;
        question.questionText = questionText;
        question.optionA = optionAt(options, 0);
        question.optionB = optionAt(options, 1);
        question.optionC = optionAt(options, 2);
        question.optionD = optionAt(options, 3);
        question.optionE = optionAt(options, 4);
        question.optionF = optionAt(options, 5);
        question.optionG = optionAt(options, 6);
        question.optionH = optionAt(options, 7);
        question.optionI = optionAt(options, 8);
        question.optionJ = optionAt(options, 9);
        question.answer = answer;
        question.explanation = explanation;
        question.imageUrls = imageUrls;
        question.sourceUrl = sourceUrl;
        question.externalId = externalId;
        return question;
    }

    private static String optionAt(List<String> options, int index) {
        return options != null && index < options.size() ? options.get(index) : null;
    }

    public List<String> getOptions() {
        List<String> options = new ArrayList<>();
        for (String option : Arrays.asList(optionA, optionB, optionC, optionD, optionE, optionF,
                optionG, optionH, optionI, optionJ)) {
            if (option != null && !option.isBlank()) {
                options.add(option);
            }
        }
        return options;
    }

    public void updateAiExplanation(String aiExplanation) {
        this.aiExplanation = aiExplanation;
    }

    public void updateImageUrls(String imageUrls) {
        this.imageUrls = imageUrls;
    }

    /**
     * 重复导入带 passage_key 的题目时，把已有题目补挂到共用材料。
     */
    public void updatePassageId(Long passageId) {
        this.passageId = passageId;
    }

    public Long getId() {
        return id;
    }

    public String getExamCode() {
        return examCode;
    }

    public Long getPassageId() {
        return passageId;
    }

    public String getSourceSection() {
        return sourceSection;
    }

    public String getSourceYear() {
        return sourceYear;
    }

    public String getSourceQuestionNo() {
        return sourceQuestionNo;
    }

    public String getCategory() {
        return category;
    }

    public String getQuestionText() {
        return questionText;
    }

    public String getOptionA() {
        return optionA;
    }

    public String getOptionB() {
        return optionB;
    }

    public String getOptionC() {
        return optionC;
    }

    public String getOptionD() {
        return optionD;
    }

    public String getAnswer() {
        return answer;
    }

    public String getExplanation() {
        return explanation;
    }

    public String getAiExplanation() {
        return aiExplanation;
    }

    public String getImageUrls() {
        return imageUrls;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public String getExternalId() {
        return externalId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
