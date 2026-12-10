package BITAmin.BE.project.repository;

import BITAmin.BE.project.dto.ProjectListRow;
import BITAmin.BE.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long>, JpaSpecificationExecutor<Project> {
    @Query("SELECT p.id FROM Project p WHERE p.title = :title")
    Optional<Long> findIdByTitle(@Param("title") String title);

    /** 목록 화면에 필요한 컬럼만 조회(description 제외). */
    @Query("""
            SELECT new BITAmin.BE.project.dto.ProjectListRow(
              p.projectId, p.thumbnail, p.ppt, p.title, p.cohort, p.category, p.period, p.member, p.award)
            FROM Project p
            ORDER BY p.projectId DESC
            """)
    List<ProjectListRow> findListRows();

}
