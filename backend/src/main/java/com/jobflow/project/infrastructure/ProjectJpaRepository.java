package com.jobflow.project.infrastructure;

import java.time.LocalDate;

import com.jobflow.project.domain.Project;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectJpaRepository extends JpaRepository<Project, Long> {

    /**
     * 项目列表：附带最近一次尚未到来的面试日期，并按该日期升序排列。
     *
     * <p>使用原生 SQL 是因为需要按相关子查询的结果排序，JPQL 难以表达。
     * 关键词与类型参数均显式转型，避免 PostgreSQL 无法推断 null 参数类型。</p>
     */
    @Query(value = """
            select p.id as "id",
                   upcoming.interview_date as "nextInterviewDate",
                   to_char(upcoming.interview_time, 'HH24:MI') as "nextInterviewTime"
            from project p
            left join lateral (
                select r.interview_date, r.interview_time
                from project_round r
                where r.project_id = p.id and r.interview_date >= current_date
                order by r.interview_date, r.interview_time nulls last
                limit 1
            ) upcoming on true
            where (cast(:keyword as text) is null
                   or lower(p.company_name) like cast(:keyword as text)
                   or lower(p.job_title) like cast(:keyword as text)
                   or lower(p.case_title) like cast(:keyword as text))
              and (cast(:projectType as varchar) is null
                   or p.project_type = cast(:projectType as varchar))
            order by "nextInterviewDate" asc nulls last, p.updated_at desc
            """,
            countQuery = """
            select count(*)
            from project p
            where (cast(:keyword as text) is null
                   or lower(p.company_name) like cast(:keyword as text)
                   or lower(p.job_title) like cast(:keyword as text)
                   or lower(p.case_title) like cast(:keyword as text))
              and (cast(:projectType as varchar) is null
                   or p.project_type = cast(:projectType as varchar))
            """,
            nativeQuery = true)
    Page<ProjectListRowView> search(@Param("keyword") String keyword,
            @Param("projectType") String projectType, Pageable pageable);

    interface ProjectListRowView {

        Long getId();

        LocalDate getNextInterviewDate();

        String getNextInterviewTime();
    }
}
