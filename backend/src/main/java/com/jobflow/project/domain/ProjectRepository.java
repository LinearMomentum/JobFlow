package com.jobflow.project.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * 项目仓储端口。
 */
public interface ProjectRepository {

    Project save(Project project);

    Optional<Project> findById(long projectId);

    boolean existsById(long projectId);

    long count();

    void delete(Project project);

    /**
     * 按关键词与项目类型分页查询；参数为 null 表示不过滤。
     *
     * <p>结果按下一轮面试日期升序、最近更新时间倒序排列；无后续面试的项目排在最后。</p>
     */
    Page<ProjectListRow> search(String keyword, String projectType, Pageable pageable);

    /**
     * 批量加载项目，避免逐条查询。
     */
    List<Project> findByIds(Collection<Long> projectIds);
}
