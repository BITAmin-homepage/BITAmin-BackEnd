package BITAmin.BE.member.dto.auth;

public record LoginResult(UserResponseDto user, String refreshToken) {
}
