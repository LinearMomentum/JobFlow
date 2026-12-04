package com.jobflow.project.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.project.domain.Project;
import com.jobflow.project.domain.ProjectRepository;
import org.springframework.stereotype.Component;

@Component
public class ProjectQueryAdapter implements ProjectQueryPort {

    private final ProjectRepository projectRepository;
    private final Clock clock;

    public ProjectQueryAdapter(ProjectRepository projectRepository, Clock clock) {
        this.projectRepository = projectRepository;
        this.clock = clock;
    }

    @Override
    public boolean exists(long projectId) {
        return projectRepository.existsById(projectId);
    }

    @Override
    public Optional<Instant> updatedAt(long projectId) {
        return projectRepository.findById(projectId).map(Project::getUpdatedAt);
    }

    @Override
    public void touch(long projectId) {
        projectRepository.findById(projectId).ifPresent(project -> {
            project.touch(Instant.now(clock));
            projectRepository.save(project);
        });
    }

    @Override
    public Optional<ProjectContext> findContext(long projectId) {
        return projectRepository.findById(projectId).map(project -> new ProjectContext(
                project.getId(),
                project.getProjectType(),
                project.projectName(),
                project.getCompanyName(),
                project.getCompanyNature(),
                project.getCompanyAddress(),
                project.getCompanyScope(),
                project.getJobTitle(),
                project.getJobDescription(),
                project.getCaseTitle(),
                project.getCaseDescription(),
                project.getUpdatedAt()));
    }
}
