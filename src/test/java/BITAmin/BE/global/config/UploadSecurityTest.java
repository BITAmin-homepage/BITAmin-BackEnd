package BITAmin.BE.global.config;

import BITAmin.BE.global.exception.GlobalExceptionHandler;
import BITAmin.BE.global.security.CustomUserDetailsService;
import BITAmin.BE.global.security.JwtAuthenticationFilter;
import BITAmin.BE.global.security.JwtProvider;
import BITAmin.BE.global.security.JwtAuthenticationEntryPoint;
import BITAmin.BE.global.security.TokenBlacklist;
import BITAmin.BE.project.controller.ProjectController;
import BITAmin.BE.project.repository.ProjectRepository;
import BITAmin.BE.project.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.mockito.Mockito.*;
import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;

@WebMvcTest(ProjectController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class, GlobalExceptionHandler.class})
class UploadSecurityTest {
    @Autowired MockMvc mvc;
    @MockBean JwtProvider jwtProvider;
    @MockBean CustomUserDetailsService uds;
    @MockBean TokenBlacklist tokenBlacklist;
    @MockBean S3Service s3; @MockBean ProjectService ps; @MockBean ProjectRepository pr;
    @MockBean PdfGhostscriptService gs; @MockBean DirectUploadService dus;
    @MockBean ProjectFileUploadService pfus;

    @Test
    void anonymous_isRejected() throws Exception {
        mvc.perform(post("/api/project/upload-url").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/project/upload-complete").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(dus);
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void member_isForbidden() throws Exception {
        mvc.perform(post("/api/project/upload-url").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(dus);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_reachesService() throws Exception {
        when(dus.createUploadUrl(any())).thenThrow(new CustomException(ErrorCode.INVALID_UPLOAD_REQUEST));
        mvc.perform(post("/api/project/upload-url").contentType("application/json")
                        .content("{\"projectId\":1,\"type\":\"ppt\",\"fileName\":\"a.pdf\",\"contentType\":\"application/pdf\",\"size\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(ErrorCode.INVALID_UPLOAD_REQUEST.getMessage()));
        verify(dus).createUploadUrl(argThat(r -> r.projectId() == 1L && r.size() == 10L));
    }
}
