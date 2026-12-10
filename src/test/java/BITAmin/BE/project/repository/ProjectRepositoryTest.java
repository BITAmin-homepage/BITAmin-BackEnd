package BITAmin.BE.project.repository;

import BITAmin.BE.project.dto.ProjectListRow;
import BITAmin.BE.project.entity.Project;
import BITAmin.BE.project.enums.Award;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 목록 JPQL이 실제 DB(H2)에서 파싱·실행되는지 확인합니다. 잘못되면 운영 서버가 시작하지 못합니다. */
@DataJpaTest
class ProjectRepositoryTest {

    @Autowired ProjectRepository repository;

    @Test
    void findListRows_returnsNewestFirst_withoutDescription() {
        repository.save(Project.builder().title("a").description("long text").cohort("15기").award(Award.GRAND_PRIZE).build());
        repository.save(Project.builder().title("b").thumbnail("https://x/t.png").build());

        List<ProjectListRow> rows = repository.findListRows();

        assertThat(rows).extracting(ProjectListRow::title).containsExactly("b", "a");
        assertThat(rows.get(1).cohort()).isEqualTo("15기");
        assertThat(rows.get(1).award()).isEqualTo(Award.GRAND_PRIZE);
        assertThat(repository.findIdByTitle("a")).isPresent();
    }
}
