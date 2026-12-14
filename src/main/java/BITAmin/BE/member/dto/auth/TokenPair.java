package BITAmin.BE.member.dto.auth;

/** 서비스 → 컨트롤러 전달용. refreshToken은 응답 본문이 아니라 HttpOnly 쿠키로만 내려간다. */
public record TokenPair(String accessToken, String refreshToken) {
}
