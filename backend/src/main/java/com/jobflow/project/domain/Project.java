package com.jobflow.project.domain;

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
@Table(name = "project")
@EntityListeners(AuditingEntityListener.class)
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_type", nullable = false, length = 32)
    private String projectType;

    @Column(name = "company_name", nullable = false, length = 200)
    private String companyName;

    @Column(name = "application_platform", length = 100)
    private String applicationPlatform;

    @Column(name = "company_nature", length = 100)
    private String companyNature;

    @Column(name = "company_address", length = 300)
    private String companyAddress;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "company_scope")
    private String companyScope;

    @Column(name = "job_title", length = 200)
    private String jobTitle;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "job_description")
    private String jobDescription;

    @Column(name = "case_title", length = 200)
    private String caseTitle;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "case_description")
    private String caseDescription;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Project() {
    }

    public static Project create(String projectType, String companyName, String applicationPlatform,
            String companyNature,
            String companyAddress, String companyScope, String jobTitle, String jobDescription,
            String caseTitle, String caseDescription) {
        Project project = new Project();
        project.projectType = projectType;
        project.companyName = companyName;
        project.applicationPlatform = applicationPlatform;
        project.companyNature = companyNature;
        project.companyAddress = companyAddress;
        project.companyScope = companyScope;
        project.jobTitle = jobTitle;
        project.jobDescription = jobDescription;
        project.caseTitle = caseTitle;
        project.caseDescription = caseDescription;
        return project;
    }

    /**
     * 派生项目名称：案件型 = 公司名 + 案件名；公司型 = 公司名 + 岗位名。
     */
    public String projectName() {
        String suffix = ProjectType.CASE_INTERVIEW.value().equals(projectType) ? caseTitle : jobTitle;
        if (suffix == null || suffix.isBlank()) {
            return companyName;
        }
        return companyName + " · " + suffix;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getProjectType() {
        return projectType;
    }

    public void setProjectType(String projectType) {
        this.projectType = projectType;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getApplicationPlatform() {
        return applicationPlatform;
    }

    public void setApplicationPlatform(String applicationPlatform) {
        this.applicationPlatform = applicationPlatform;
    }

    public String getCompanyNature() {
        return companyNature;
    }

    public void setCompanyNature(String companyNature) {
        this.companyNature = companyNature;
    }

    public String getCompanyAddress() {
        return companyAddress;
    }

    public void setCompanyAddress(String companyAddress) {
        this.companyAddress = companyAddress;
    }

    public String getCompanyScope() {
        return companyScope;
    }

    public void setCompanyScope(String companyScope) {
        this.companyScope = companyScope;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public void setJobTitle(String jobTitle) {
        this.jobTitle = jobTitle;
    }

    public String getJobDescription() {
        return jobDescription;
    }

    public void setJobDescription(String jobDescription) {
        this.jobDescription = jobDescription;
    }

    public String getCaseTitle() {
        return caseTitle;
    }

    public void setCaseTitle(String caseTitle) {
        this.caseTitle = caseTitle;
    }

    public String getCaseDescription() {
        return caseDescription;
    }

    public void setCaseDescription(String caseDescription) {
        this.caseDescription = caseDescription;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
