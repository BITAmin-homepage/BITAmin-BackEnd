package BITAmin.BE.member.controller;

import BITAmin.BE.global.config.SecurityConfig;
import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.global.exception.GlobalExceptionHandler;
import BITAmin.BE.global.security.CustomUserDetailsService;
import BITAmin.BE.global.security.JwtAuthenticationEntryPoint;
import BITAmin.BE.global.security.JwtAuthenticationFilter;
import BITAmin.BE.global.security.JwtProvider;
import BITAmin.BE.global.security.TokenBlacklist;
import BITAmin.BE.member.dto.auth.LoginRequestDto;
import BITAmin.BE.member.dto.auth.LoginResult;
import BITAmin.BE.member.dto.auth.TokenPair;
import BITAmin.BE.member.dto.auth.UserResponseDto;
import BITAmin.BE.member.service.AuthService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class, GlobalExceptionHandler.class})
class AuthControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AuthService authService;
    @MockBean JwtProvider jwtProvider;
    @MockBean CustomUserDetailsService uds;
    @MockBean TokenBlacklist tokenBlacklist;

    @Test
    void login_setsHttpOnlyRefreshCookie_andKeepsBodyFormat() throws Exception {
        UserResponseDto user = new UserResponseDto("1", null, null, null, null, "민지", "a@bitamin.kr",
                null, null, "access-1", null);
        when(authService.login(any(LoginRequestDto.class))).thenReturn(new LoginResult(user, "refresh-1"));
        when(jwtProvider.getRefreshExpirationMillis()).thenReturn(2_592_000_000L);

        mvc.perform(post("/api/auth/login").contentType("application/json")
                        .content("{\"username\":\"minji\",\"password\":\"pw\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").value("access-1"))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("refreshToken=refresh-1"), containsString("HttpOnly"),
                        containsString("Secure"), containsString("SameSite=Lax"),
                        containsString("Path=/api/auth"), containsString("Max-Age=2592000"))));
    }

    @Test
    void reissue_readsCookie_returnsNewAccessAndRotatesCookie() throws Exception {
        when(authService.reissue("refresh-1")).thenReturn(new TokenPair("access-2", "refresh-2"));
        when(jwtProvider.getRefreshExpirationMillis()).thenReturn(2_592_000_000L);

        mvc.perform(post("/api/auth/reissue").cookie(new Cookie("refreshToken", "refresh-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").value("access-2"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refreshToken=refresh-2")));
    }

    @Test
    void reissue_withoutCookie_is401() throws Exception {
        when(authService.reissue(null)).thenThrow(new CustomException(ErrorCode.INVALID_REFRESH_TOKEN));

        mvc.perform(post("/api/auth/reissue"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_REFRESH_TOKEN.getCode()));
    }

    @Test
    void logout_clearsCookie() throws Exception {
        // 로그아웃은 토큰이 만료됐어도 permitAll이라 성공해야 한다
        when(jwtProvider.extractAccessToken(any())).thenReturn("access-1");
        when(jwtProvider.validateAccessToken("access-1")).thenThrow(new CustomException(ErrorCode.TOKEN_EXPIRED));

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer access-1"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("refreshToken="), containsString("Max-Age=0"))));
        verify(authService).logout("access-1");
    }

    @Test
    void expiredAccessToken_onProtectedApi_is401WithTokenExpiredCode() throws Exception {
        when(jwtProvider.extractAccessToken(any())).thenReturn("expired");
        when(jwtProvider.validateAccessToken("expired")).thenThrow(new CustomException(ErrorCode.TOKEN_EXPIRED));

        mvc.perform(get("/api/members/me").header("Authorization", "Bearer expired"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(501));
    }

    @Test
    void blacklistedAccessToken_isRejected() throws Exception {
        Claims claims = Jwts.claims().setSubject("a@bitamin.kr");
        when(jwtProvider.extractAccessToken(any())).thenReturn("logged-out");
        when(jwtProvider.validateAccessToken("logged-out")).thenReturn(claims);
        when(tokenBlacklist.contains("logged-out")).thenReturn(true);

        mvc.perform(get("/api/members/me").header("Authorization", "Bearer logged-out"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCode.INVALID_TOKEN.getCode()));
        verifyNoInteractions(uds);
    }

    @Test
    void noToken_onProtectedApi_is401() throws Exception {
        mvc.perform(get("/api/members/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCode.UNAUTHORIZED.getCode()));
    }
}
