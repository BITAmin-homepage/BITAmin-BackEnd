package BITAmin.BE.global.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        Integer code
) {
    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(true, message, data, null);
    }

    public static <T> ApiResponse<T> fail(String message) {
        return new ApiResponse<>(false, message, null, null);
    }

    /** 클라이언트가 분기할 수 있도록 ErrorCode 번호를 함께 내려준다 (예: 501 = access 토큰 만료 → 재발급) */
    public static <T> ApiResponse<T> fail(String message, int code) {
        return new ApiResponse<>(false, message, null, code);
    }
}
