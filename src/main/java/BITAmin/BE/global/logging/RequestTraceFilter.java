package BITAmin.BE.global.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * 모든 요청에 traceId(8자리)를 붙이고, 끝나면 한 줄로 남긴다.
 * <pre>[a1b2c3d4] POST /api/project/upload-complete -> 503 (12ms) user=admin@...</pre>
 * traceId는 로그에만 남고 응답(본문·헤더)으로는 내보내지 않는다. 같은 요청에서 나온 여러 줄을 묶어 보는 용도.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTraceFilter extends OncePerRequestFilter {
    public static final String TRACE_ID = "traceId";
    /** JwtAuthenticationFilter가 인증에 성공하면 MDC에 넣는 사용자(이메일) */
    public static final String USER = "user";

    public static String currentTraceId() {
        return MDC.get(TRACE_ID);
    }

    /** 로그 앞머리: [traceId] METHOD /path user=... */
    public static String describe(HttpServletRequest request) {
        String user = MDC.get(USER);
        return "[" + currentTraceId() + "] " + request.getMethod() + " " + request.getRequestURI()
                + (user != null ? " user=" + user : "");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String traceId = UUID.randomUUID().toString().substring(0, 8);
        MDC.put(TRACE_ID, traceId);
        long start = System.currentTimeMillis();
        try {
            chain.doFilter(request, response);
        } finally {
            if (!"OPTIONS".equals(request.getMethod())) {
                logRequest(request, response.getStatus(), System.currentTimeMillis() - start);
            }
            MDC.remove(TRACE_ID);
            MDC.remove(USER);
        }
    }

    private void logRequest(HttpServletRequest request, int status, long ms) {
        String line = describe(request).replaceFirst(" user=", " -> " + status + " (" + ms + "ms) user=");
        if (!line.contains(" -> ")) {
            line = line + " -> " + status + " (" + ms + "ms)";
        }
        if (status >= 500) {
            log.error(line);
        } else if (status >= 400) {
            log.warn(line);
        } else {
            log.info(line);
        }
    }
}
