package com.jobflow.common.query;

import java.time.Instant;
import java.util.Optional;

/**
 * 跨模块只读/触达端口：项目存在性、项目上下文、最近更新时间。由 M1 实现。
 */
public interface ProjectQueryPort {

    boolean exists(long projectId);

    Optional<Instant> updatedAt(long projectId);

    /**
     * 项目域子数据写入后回写项目最近更新时间。
     */
    void touch(long projectId);

    Optional<ProjectContext> findContext(long projectId);

    record ProjectContext(long id, String projectType, String projectName, String companyName,
            String companyNature, String companyAddress, String companyScope, String jobTitle,
            String jobDescription, String caseTitle, String caseDescription, Instant updatedAt) {
    }
}
