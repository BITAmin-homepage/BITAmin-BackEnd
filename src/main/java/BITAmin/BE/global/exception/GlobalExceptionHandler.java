package BITAmin.BE.global.exception;

import BITAmin.BE.global.dto.ApiResponse;
import BITAmin.BE.global.logging.RequestTraceFilter;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestCookieException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 예외를 종류별로 나눠 응답한다. 사용자에게는 일반적인 원인 범주(메시지·코드)만 보여 주고,
 * 자세한 원인과 요청 번호(traceId)는 서버 로그에만 "[traceId] METHOD /path user=... -> 예외: 메시지" 형식으로 남긴다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(CustomException.class)
    public ResponseEntity<ApiResponse<String>> handleCustomException(CustomException ex, HttpServletRequest request) {
        ErrorCode errorCode = ex.getErrorCode();
        if (errorCode.getHttpStatus().is5xxServerError()) {
            log.error("{} -> {}({})", RequestTraceFilter.describe(request), errorCode.name(), errorCode.getCode(), ex);
        } else {
            log.warn("{} -> {}({})", RequestTraceFilter.describe(request), errorCode.name(), errorCode.getCode());
        }
        return respond(errorCode);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<String>> handleResponseStatus(ResponseStatusException ex, HttpServletRequest request) {
        log.warn("{} -> {} {}", RequestTraceFilter.describe(request), ex.getStatusCode(), ex.getReason());
        return ResponseEntity
                .status(ex.getStatusCode())
                .body(ApiResponse.fail(ex.getReason()));
    }

    /** @PreAuthorize 거부. 아래 Exception 처리기에 잡혀 500이 되지 않도록 403으로 응답 */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<String>> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("{} -> 권한 없음", RequestTraceFilter.describe(request));
        return respond(ErrorCode.FORBIDDEN);
    }

    // ---- 요청 자체가 잘못된 경우 (4xx) ----

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MissingRequestCookieException.class
    })
    public ResponseEntity<ApiResponse<String>> handleBadRequest(Exception ex, HttpServletRequest request) {
        log.warn("{} -> 잘못된 요청 {}: {}", RequestTraceFilter.describe(request), ex.getClass().getSimpleName(), ex.getMessage());
        return respond(ErrorCode.BAD_REQUEST);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<String>> handleTooLarge(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        log.warn("{} -> 업로드 용량 초과: {}", RequestTraceFilter.describe(request), ex.getMessage());
        return respond(ErrorCode.FILE_TOO_LARGE);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<String>> handleMethod(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        log.warn("{} -> 지원하지 않는 메서드", RequestTraceFilter.describe(request));
        return respond(ErrorCode.METHOD_NOT_ALLOWED);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<String>> handleNoResource(NoResourceFoundException ex, HttpServletRequest request) {
        log.warn("{} -> 없는 경로", RequestTraceFilter.describe(request));
        return respond(ErrorCode.RESOURCE_NOT_FOUND);
    }

    // ---- 서버·외부 시스템 장애 (5xx): 스택트레이스를 남긴다 ----

    @ExceptionHandler({RedisConnectionFailureException.class, RedisSystemException.class})
    public ResponseEntity<ApiResponse<String>> handleRedis(DataAccessException ex, HttpServletRequest request) {
        logServerError(request, "Redis 장애", ex);
        return respond(ErrorCode.REDIS_UNAVAILABLE);
    }

    @ExceptionHandler({
            software.amazon.awssdk.core.exception.SdkException.class,
            com.amazonaws.AmazonClientException.class
    })
    public ResponseEntity<ApiResponse<String>> handleStorage(Exception ex, HttpServletRequest request) {
        logServerError(request, "S3 오류", ex);
        return respond(ErrorCode.STORAGE_UNAVAILABLE);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiResponse<String>> handleDb(DataAccessException ex, HttpServletRequest request) {
        logServerError(request, "DB 오류", ex);
        return respond(ErrorCode.DB_ERROR);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<String>> handleOtherException(Exception ex, HttpServletRequest request) {
        logServerError(request, "처리되지 않은 예외", ex);
        return respond(ErrorCode.UNEXPECTED_ERROR);
    }

    private static void logServerError(HttpServletRequest request, String kind, Exception ex) {
        Throwable root = rootCause(ex);
        log.error("{} -> {}: {}: {}", RequestTraceFilter.describe(request), kind,
                root.getClass().getSimpleName(), root.getMessage(), ex);
    }

    private static Throwable rootCause(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return t;
    }

    private static ResponseEntity<ApiResponse<String>> respond(ErrorCode errorCode) {
        HttpStatus status = errorCode.getHttpStatus();
        return ResponseEntity
                .status(status)
                .body(ApiResponse.fail(errorCode.getMessage(), errorCode.getCode()));
    }
}
