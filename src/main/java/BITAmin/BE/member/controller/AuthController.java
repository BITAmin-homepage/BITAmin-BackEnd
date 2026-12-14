package BITAmin.BE.member.controller;


import BITAmin.BE.global.dto.ApiResponse;
import BITAmin.BE.global.security.JwtProvider;
import BITAmin.BE.member.dto.auth.LoginRequestDto;
import BITAmin.BE.member.dto.auth.LoginResult;
import BITAmin.BE.member.dto.auth.ReissueResponseDto;
import BITAmin.BE.member.dto.auth.SignupRequestDto;
import BITAmin.BE.member.dto.auth.TokenPair;
import BITAmin.BE.member.dto.auth.UserResponseDto;
import BITAmin.BE.member.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {
    public static final String REFRESH_COOKIE = "refreshToken";
    private static final String REFRESH_COOKIE_PATH = "/api/auth";

    private final JwtProvider jwtProvider;
    private final AuthService authService;

    /** 로컬 http 개발 환경에서만 false로 둔다 */
    @Value("${jwt.cookie-secure:true}")
    private boolean cookieSecure;

    @PostMapping("/register")
    public ResponseEntity<String> signUp(@RequestBody SignupRequestDto dto){
        authService.signup(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body("회원가입이 완료되었습니다.");
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<UserResponseDto>> login(@RequestBody LoginRequestDto dto){
        LoginResult result = authService.login(dto);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(result.refreshToken()).toString())
                .body(ApiResponse.success("로그인 성공", result.user()));
    }

    /** HttpOnly 쿠키의 refresh 토큰으로 access 토큰 재발급. refresh 토큰도 새 값으로 교체된다. */
    @PostMapping("/reissue")
    public ResponseEntity<ApiResponse<ReissueResponseDto>> reissue(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        TokenPair tokens = authService.reissue(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(tokens.refreshToken()).toString())
                .body(ApiResponse.success("토큰 재발급 성공", new ReissueResponseDto(tokens.accessToken())));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(HttpServletRequest request) {
        authService.logout(jwtProvider.extractAccessToken(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, expiredRefreshCookie().toString())
                .body(ApiResponse.success("로그아웃 성공", null));
    }

    private ResponseCookie refreshCookie(String refreshToken) {
        return baseCookie(refreshToken)
                .maxAge(Duration.ofMillis(jwtProvider.getRefreshExpirationMillis()))
                .build();
    }

    private ResponseCookie expiredRefreshCookie() {
        return baseCookie("").maxAge(0).build();
    }

    private ResponseCookie.ResponseCookieBuilder baseCookie(String value) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path(REFRESH_COOKIE_PATH);
    }
}
