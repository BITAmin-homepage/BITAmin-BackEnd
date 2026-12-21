package BITAmin.BE.global.exception;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import org.springframework.http.HttpStatus;
@Getter
@AllArgsConstructor
public enum ErrorCode {
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, 401, "인증이 필요합니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, 402, "해당 사용자를 찾을 수 없습니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, 403, "권한이 없습니다."),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, 404, "리소스를 찾을 수 없습니다."),
    UNAPPROVED_USER(HttpStatus.UNAUTHORIZED, 406, "승인되지 않은 사용자입니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, 407, "아이디 또는 비밀번호가 올바르지 않습니다."),
    REJECTED_USER(HttpStatus.FORBIDDEN, 408, "가입이 거절된 계정입니다."),

    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, 500, "서버 에러입니다."),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, 501, "만료된 토큰입니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, 502, "지원하지 않는 형식의 토큰입니다."),
    INVALID_SIGNATURE(HttpStatus.UNAUTHORIZED, 503, "서명이 일치하지 않습니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, 504, "다시 로그인해 주세요."),

    FILE_UPLOAD_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 600, "파일 업로드에 실패했습니다."),
    DB_NOT_FOUND(HttpStatus.INTERNAL_SERVER_ERROR, 601, "해당 id와 일치하는 객체가 없습니다."),
    FILE_DELETE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 602, "파일 삭제에 실패했습니다."),
    INVALID_UPLOAD_REQUEST(HttpStatus.BAD_REQUEST, 603, "업로드 요청이 올바르지 않습니다."),
    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, 604, "파일 용량이 너무 큽니다."),
    BAD_REQUEST(HttpStatus.BAD_REQUEST, 605, "요청 형식이 올바르지 않습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, 606, "지원하지 않는 요청 방식입니다."),

    // 외부 시스템 장애: 사용자에게는 일반적인 문구만 보여 주고, 원인(Redis·S3·DB)과 traceId는 서버 로그에만 남긴다
    REDIS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, 700, "일시적인 서버 문제로 요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    STORAGE_UNAVAILABLE(HttpStatus.BAD_GATEWAY, 701, "파일 처리 중 문제가 발생했습니다. 잠시 후 다시 시도해 주세요."),
    DB_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, 702, "데이터 처리 중 오류가 발생했습니다."),
    UNEXPECTED_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, 799, "서버 내부 오류가 발생했습니다.");
    private final HttpStatus httpStatus;
    private final int code;
    private final String message;
}
