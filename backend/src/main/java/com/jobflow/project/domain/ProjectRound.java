package com.jobflow.project.domain;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "project_round")
@EntityListeners(AuditingEntityListener.class)
public class ProjectRound {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "round_no", nullable = false)
    private Short roundNo;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "interview_date", nullable = false)
    private LocalDate interviewDate;

    @Column(name = "planned_duration_minutes", nullable = false)
    private Integer plannedDurationMinutes;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProjectRound() {
    }

    public static ProjectRound create(Long projectId, short roundNo, String name,
            LocalDate interviewDate, int plannedDurationMinutes) {
        ProjectRound round = new ProjectRound();
        round.projectId = projectId;
        round.roundNo = roundNo;
        round.name = name;
        round.interviewDate = interviewDate;
        round.plannedDurationMinutes = plannedDurationMinutes;
        return round;
    }

    public void update(String name, LocalDate interviewDate, int plannedDurationMinutes) {
        this.name = name;
        this.interviewDate = interviewDate;
        this.plannedDurationMinutes = plannedDurationMinutes;
    }

    public Long getId() {
        return id;
    }

    public Long getProjectId() {
        return projectId;
    }

    public Short getRoundNo() {
        return roundNo;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public LocalDate getInterviewDate() {
        return interviewDate;
    }

    public void setInterviewDate(LocalDate interviewDate) {
        this.interviewDate = interviewDate;
    }

    public Integer getPlannedDurationMinutes() {
        return plannedDurationMinutes;
    }

    public void setPlannedDurationMinutes(Integer plannedDurationMinutes) {
        this.plannedDurationMinutes = plannedDurationMinutes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
