package BITAmin.BE.global.security;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.member.entity.Member;
import BITAmin.BE.member.enums.Role;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtProviderTest {
    private JwtProvider provider;
    private final Member member = Member.builder().email("a@bitamin.kr").role(Role.MEMBER).build();

    @BeforeEach
    void setUp() {
        provider = newProvider(60_000L, 120_000L);
    }

    static JwtProvider newProvider(long accessMillis, long refreshMillis) {
        JwtProvider p = new JwtProvider();
        ReflectionTestUtils.setField(p, "secretKey", "test-secret-test-secret-test-secret-1234");
        ReflectionTestUtils.setField(p, "accessTKExpirationTime", accessMillis);
        ReflectionTestUtils.setField(p, "refreshTKExpirationTime", refreshMillis);
        p.init();
        return p;
    }

    @Test
    void accessAndRefreshTokens_areNotInterchangeable() {
        String access = provider.createAccessToken(member);
        String refresh = provider.createRefreshToken(member);

        assertThat(provider.validateAccessToken(access).getSubject()).isEqualTo("a@bitamin.kr");
        assertThat(provider.validateRefreshToken(refresh).getSubject()).isEqualTo("a@bitamin.kr");

        assertThatThrownBy(() -> provider.validateAccessToken(refresh))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_TOKEN);
        assertThatThrownBy(() -> provider.validateRefreshToken(access))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
    }

    @Test
    void tokensIssuedTogether_areUnique() {
        assertThat(provider.createRefreshToken(member)).isNotEqualTo(provider.createRefreshToken(member));
    }

    @Test
    void expiredAccessToken_reportsTokenExpired() {
        JwtProvider expired = newProvider(-1_000L, -1_000L);
        String access = expired.createAccessToken(member);

        assertThatThrownBy(() -> provider.validateAccessToken(access))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.TOKEN_EXPIRED);
        assertThatThrownBy(() -> provider.validateRefreshToken(expired.createRefreshToken(member)))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
    }

    @Test
    void remainingMillis_isWithinLifetime() {
        Claims claims = provider.validateAccessToken(provider.createAccessToken(member));
        assertThat(provider.getRemainingMillis(claims)).isBetween(1L, 60_000L);
    }
}
