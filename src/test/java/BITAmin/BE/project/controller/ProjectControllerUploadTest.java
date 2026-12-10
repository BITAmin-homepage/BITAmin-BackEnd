package BITAmin.BE.project.controller;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.global.exception.GlobalExceptionHandler;
import BITAmin.BE.project.repository.ProjectRepository;
import BITAmin.BE.project.service.DirectUploadService;
import BITAmin.BE.project.service.PdfGhostscriptService;
import BITAmin.BE.project.service.ProjectService;
import BITAmin.BE.project.service.S3Service;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.File;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProjectControllerUploadTest {

    private static final int TEN_MB = 10 * 1024 * 1024;

    private final S3Service s3 = mock(S3Service.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final PdfGhostscriptService gs = mock(PdfGhostscriptService.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new ProjectController(s3, projectService, projectRepository, gs,
                    mock(DirectUploadService.class)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void exactly10MB_isUploadedWithoutCompression() throws Exception {
        when(s3.uploadFile(any(), eq("pdf"))).thenReturn("https://u");

        mvc.perform(multipart("/api/project/upload").file(pdf(TEN_MB)).param("type", "pdf").param("projectId", "1"))
                .andExpect(status().isOk());

        verifyNoInteractions(gs);
    }

    @Test
    void justOver10MB_pdf_isCompressed() throws Exception {
        when(gs.shrinkPdfIfOverLimit(any(File.class), eq((long) TEN_MB))).thenAnswer(inv -> inv.getArgument(0));
        when(s3.uploadPdf(any(File.class))).thenReturn("https://c");

        mvc.perform(multipart("/api/project/upload").file(pdf(TEN_MB + 1)).param("type", "pdf").param("projectId", "1"))
                .andExpect(status().isOk());

        verify(gs).shrinkPdfIfOverLimit(any(File.class), eq((long) TEN_MB));
        verify(s3, never()).uploadFile(any(), anyString());
    }

    @Test
    void failure_returnsStandardError_withoutInternalMessage() throws Exception {
        when(s3.uploadFile(any(), anyString())).thenThrow(new IllegalStateException("secret internal detail"));

        mvc.perform(multipart("/api/project/upload").file(pdf(10)).param("type", "pdf").param("projectId", "1"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(ErrorCode.FILE_UPLOAD_FAILED.getMessage()));
    }

    @Test
    void customException_keepsItsStatus() throws Exception {
        when(s3.uploadFile(any(), anyString())).thenReturn("https://u");
        doThrow(new CustomException(ErrorCode.DB_NOT_FOUND)).when(projectService).saveUrl(anyString(), anyString(), anyLong());

        mvc.perform(multipart("/api/project/upload").file(pdf(10)).param("type", "pdf").param("projectId", "1"))
                .andExpect(jsonPath("$.message").value(ErrorCode.DB_NOT_FOUND.getMessage()));
    }

    private static MockMultipartFile pdf(int size) {
        return new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[size]);
    }

    @Test
    void delete_byProjectId_skipsTitleLookup() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/project").param("projectId", "5"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        verify(projectService).deleteProjectWithFiles(5L);
        verify(projectRepository, never()).findIdByTitle(any());
    }

    @Test
    void delete_byTitle_stillWorksForOldFrontend() throws Exception {
        when(projectRepository.findIdByTitle("t")).thenReturn(java.util.Optional.of(9L));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/project").param("projectTitle", "t"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        verify(projectService).deleteProjectWithFiles(9L);
    }
}
