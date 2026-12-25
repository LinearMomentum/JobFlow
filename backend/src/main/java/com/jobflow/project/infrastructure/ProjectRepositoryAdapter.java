package com.jobflow.project.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.jobflow.project.domain.Project;
import com.jobflow.project.domain.ProjectListRow;
import com.jobflow.project.domain.ProjectRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectRepositoryAdapter implements ProjectRepository {

    private final ProjectJpaRepository jpaRepository;

    public ProjectRepositoryAdapter(ProjectJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Project save(Project project) {
        return jpaRepository.save(project);
    }

    @Override
    public Optional<Project> findById(long projectId) {
        return jpaRepository.findById(projectId);
    }

    @Override
    public boolean existsById(long projectId) {
        return jpaRepository.existsById(projectId);
    }

    @Override
    public long count() {
        return jpaRepository.count();
    }

    @Override
    public void delete(Project project) {
        jpaRepository.delete(project);
    }

    @Override
    public Page<ProjectListRow> search(String keyword, String projectType, Pageable pageable) {
        String pattern = keyword == null || keyword.isBlank()
                ? null
                : "%" + keyword.toLowerCase(Locale.ROOT) + "%";
        return jpaRepository.search(pattern, projectType, pageable)
                .map(row -> new ProjectListRow(row.getId(), row.getNextInterviewDate(), row.getNextInterviewTime()));
    }

    @Override
    public List<Project> findByIds(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return List.of();
        }
        return jpaRepository.findAllById(projectIds);
    }
}
