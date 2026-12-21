package BITAmin.BE.global.security;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.global.logging.RequestTraceFilter;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    /** 인증 실패 이유. 보호된 API라면 JwtAuthenticationEntryPoint가 이 값으로 응답 코드를 정한다. */
    public static final String AUTH_ERROR_ATTRIBUTE = "authError";

    private final JwtProvider jwtProvider;
    private final CustomUserDetailsService userDetailsService;
    private final TokenBlacklist tokenBlacklist;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = jwtProvider.extractAccessToken(request);
        if (token != null) {
            authenticate(request, token);
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, String token) {
        try {
            Claims claims = jwtProvider.validateAccessToken(token);
            if (isBlacklisted(token)) {
                request.setAttribute(AUTH_ERROR_ATTRIBUTE, ErrorCode.INVALID_TOKEN);
                return;
            }
            UserDetails userDetails = userDetailsService.loadUserByUsername(claims.getSubject());
            Authentication auth = new UsernamePasswordAuthenticationToken(
                    userDetails, null, userDetails.getAuthorities()
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
            MDC.put(RequestTraceFilter.USER, claims.getSubject());
        } catch (CustomException e) {
            request.setAttribute(AUTH_ERROR_ATTRIBUTE, e.getErrorCode());
        } catch (UsernameNotFoundException e) {
            request.setAttribute(AUTH_ERROR_ATTRIBUTE, ErrorCode.INVALID_TOKEN);
        }
    }

    /**
     * 로그아웃 블랙리스트 확인. Redis가 죽어도 사이트 전체가 멈추지 않도록
     * 확인을 건너뛰고 통과시킨다(서명·만료 검증은 이미 통과한 토큰).
     */
    private boolean isBlacklisted(String token) {
        try {
            return tokenBlacklist.contains(token);
        } catch (DataAccessException e) {
            log.warn("Redis 연결 실패로 블랙리스트 확인 생략: {}", e.getMostSpecificCause().getMessage());
            return false;
        }
    }
}
