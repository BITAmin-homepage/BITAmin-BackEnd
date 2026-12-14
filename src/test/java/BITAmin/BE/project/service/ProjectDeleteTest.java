package BITAmin.BE.project.service;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.util.CdnUrls;
import BITAmin.BE.project.entity.Project;
import BITAmin.BE.project.repository.ProjectRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectDeleteTest {

    private final ProjectRepository repo = mock(ProjectRepository.class);
    private final S3Service s3 = mock(S3Service.class);
    private final ProjectService service = new ProjectService(repo, new CdnUrls("", "b"), s3);

    @Test
    void deletesRowThenItsFiles() {
        Project p = Project.builder().projectId(5L)
                .thumbnail("https://b.s3.amazonaws.com/thumbnail/t.png")
                .ppt("https://b.s3.amazonaws.com/pdf/x.pdf").build();
        when(repo.findById(5L)).thenReturn(Optional.of(p));
        when(s3.keyOf(p.getThumbnail())).thenReturn("thumbnail/t.png");
        when(s3.keyOf(p.getPpt())).thenReturn("pdf/x.pdf");

        service.deleteProjectWithFiles(5L);

        var order = inOrder(repo, s3);
        order.verify(repo).delete(p);
        order.verify(s3).deleteObject("thumbnail/t.png");
        order.verify(s3).deleteObject("pdf/x.pdf");
    }

    @Test
    void fileDeleteFailure_doesNotFailRequest() {
        Project p = Project.builder().projectId(6L).thumbnail("https://b.s3.amazonaws.com/thumbnail/t.png").build();
        when(repo.findById(6L)).thenReturn(Optional.of(p));
        when(s3.keyOf(p.getThumbnail())).thenReturn("thumbnail/t.png");
        doThrow(new RuntimeException("s3 down")).when(s3).deleteObject("thumbnail/t.png");

        service.deleteProjectWithFiles(6L);

        verify(repo).delete(p);
    }

    @Test
    void missingProject_throws() {
        when(repo.findById(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteProjectWithFiles(7L)).isInstanceOf(CustomException.class);
        verify(repo, never()).delete(any(Project.class));
    }

    @Test
    void resolveProjectId_prefersIdOverTitle() {
        org.assertj.core.api.Assertions.assertThat(service.resolveProjectId(5L, "t")).isEqualTo(5L);
        verify(repo, never()).findIdByTitle(any());
    }

    @Test
    void resolveProjectId_byTitle_stillWorksForOldFrontend() {
        when(repo.findIdByTitle("t")).thenReturn(Optional.of(9L));
        org.assertj.core.api.Assertions.assertThat(service.resolveProjectId(null, "t")).isEqualTo(9L);
        assertThatThrownBy(() -> service.resolveProjectId(null, " ")).isInstanceOf(CustomException.class);
    }
}
