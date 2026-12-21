package BITAmin.BE.global.config;

import BITAmin.BE.global.exception.GlobalExceptionHandler;
import BITAmin.BE.global.security.CustomUserDetailsService;
import BITAmin.BE.global.security.JwtAuthenticationFilter;
import BITAmin.BE.global.security.JwtProvider;
import BITAmin.BE.global.security.JwtAuthenticationEntryPoint;
import BITAmin.BE.global.security.MemberAccess;
import BITAmin.BE.global.security.TokenBlacklist;
import BITAmin.BE.member.controller.MemberController;
import BITAmin.BE.member.entity.Member;
import BITAmin.BE.member.repository.MemberRepository;
import BITAmin.BE.member.service.MemberService;
import BITAmin.BE.project.controller.ProjectController;
import BITAmin.BE.project.repository.ProjectRepository;
import BITAmin.BE.project.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** #28: 프로젝트 쓰기는 ADMIN만, 회원 승인·삭제는 ADMIN만, 회원 정보 수정은 본인 또는 ADMIN만 */
@WebMvcTest({ProjectController.class, MemberController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class, MemberAccess.class,
        JwtAuthenticationEntryPoint.class})
class ApiAuthorizationTest {
    private static final String ME = "me@bitamin.kr";

    @Autowired MockMvc mvc;
    @MockBean JwtProvider jwtProvider;
    @MockBean CustomUserDetailsService uds;
    @MockBean TokenBlacklist tokenBlacklist;
    @MockBean MemberRepository memberRepository;
    @MockBean MemberService memberService;
    @MockBean S3Service s3; @MockBean ProjectService ps; @MockBean ProjectRepository pr;
    @MockBean PdfGhostscriptService gs; @MockBean DirectUploadService dus;
    @MockBean ProjectFileUploadService pfus;

    @BeforeEach
    void setUp() {
        when(memberRepository.findByEmail(ME)).thenReturn(Optional.of(Member.builder().memberId(1L).email(ME).build()));
        when(ps.getAllProjects()).thenReturn(List.of());
        when(ps.resolveProjectId(any(), any())).thenAnswer(inv -> inv.getArgument(0));
    }

    // ---- 프로젝트 ----

    @Test
    void anonymous_canReadProjects_butCannotWrite() throws Exception {
        mvc.perform(get("/api/project/all")).andExpect(status().isOk());
        mvc.perform(post("/api/project/uploadInfo").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/project/1").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/project").param("projectId", "1")).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/project/upload").file(new MockMultipartFile("file", new byte[1]))
                        .param("type", "thumbnail").param("projectId", "1"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(s3);
        verify(ps, never()).deleteProjectWithFiles(any());
    }

    @Test
    @WithMockUser(username = ME, roles = "MEMBER")
    void member_cannotWriteProjects() throws Exception {
        mvc.perform(delete("/api/project").param("projectId", "1")).andExpect(status().isForbidden());
        mvc.perform(post("/api/project/uploadInfo").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        verify(ps, never()).deleteProjectWithFiles(any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_canDeleteProject() throws Exception {
        mvc.perform(delete("/api/project").param("projectId", "1")).andExpect(status().isOk());
        verify(ps).deleteProjectWithFiles(1L);
    }

    /** Redis가 죽어도 블랙리스트 확인만 건너뛰고, 서명·만료가 유효한 토큰은 그대로 통과 */
    @Test
    void redisDown_validTokenStillAuthenticates() throws Exception {
        io.jsonwebtoken.Claims claims = org.mockito.Mockito.mock(io.jsonwebtoken.Claims.class);
        when(claims.getSubject()).thenReturn(ME);
        when(jwtProvider.extractAccessToken(any())).thenReturn("access");
        when(jwtProvider.validateAccessToken("access")).thenReturn(claims);
        when(tokenBlacklist.contains("access"))
                .thenThrow(new org.springframework.data.redis.RedisConnectionFailureException("Unable to connect to Redis"));
        when(uds.loadUserByUsername(ME)).thenReturn(org.springframework.security.core.userdetails.User
                .withUsername(ME).password("x").roles("ADMIN").build());

        mvc.perform(delete("/api/project").param("projectId", "1")).andExpect(status().isOk());
        verify(ps).deleteProjectWithFiles(1L);
    }

    // ---- 회원 관리(ADMIN) ----

    @Test
    void anonymous_cannotApproveMember() throws Exception {
        mvc.perform(put("/api/members/status/2")).andExpect(status().isUnauthorized());
        verify(memberService, never()).approveMember(any());
    }

    @Test
    @WithMockUser(username = ME, roles = "MEMBER")
    void member_cannotApproveListOrDeleteMembers() throws Exception {
        mvc.perform(put("/api/members/status/1")).andExpect(status().isForbidden());
        mvc.perform(get("/api/members")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/members/2")).andExpect(status().isForbidden());
        verify(memberService, never()).approveMember(any());
        verify(memberService, never()).deleteMember(any());
        verify(memberService, never()).getMembersByStatus(any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_canApproveMember() throws Exception {
        mvc.perform(put("/api/members/status/2")).andExpect(status().isOk());
        verify(memberService).approveMember(2L);
    }

    // ---- 본인 확인 ----

    @Test
    @WithMockUser(username = ME, roles = "MEMBER")
    void member_canEditSelf_butNotOthers() throws Exception {
        mvc.perform(put("/api/members/update/1").contentType("application/json").content("{}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/members/update/2").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        verify(memberService).updateMember(eq(1L), any());
        verify(memberService, never()).updateMember(eq(2L), any());
    }

    @Test
    @WithMockUser(username = ME, roles = "MEMBER")
    void member_cannotTouchOthersProfileOrInfo() throws Exception {
        mvc.perform(multipart("/api/members/upload/profile").file(new MockMultipartFile("file", new byte[1]))
                        .param("memberId", "2"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/members").param("memberId", "2")).andExpect(status().isForbidden());
        mvc.perform(get("/api/members/2")).andExpect(status().isForbidden());
        verifyNoInteractions(s3);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_canEditAnyMember() throws Exception {
        mvc.perform(put("/api/members/update/2").contentType("application/json").content("{}"))
                .andExpect(status().isOk());
        verify(memberService).updateMember(eq(2L), any());
    }

    @Test
    void anonymous_canReadMemberIntro() throws Exception {
        mvc.perform(get("/api/members/all")).andExpect(status().isOk());
    }
}
