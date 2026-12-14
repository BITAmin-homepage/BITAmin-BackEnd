package BITAmin.BE.member.service;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.global.security.JwtProvider;
import BITAmin.BE.global.security.TokenBlacklist;
import BITAmin.BE.global.util.RedisClient;
import BITAmin.BE.member.dto.auth.LoginRequestDto;
import BITAmin.BE.member.dto.auth.LoginResult;
import BITAmin.BE.member.dto.auth.TokenPair;
import BITAmin.BE.member.entity.Member;
import BITAmin.BE.member.enums.Role;
import BITAmin.BE.member.enums.Status;
import BITAmin.BE.member.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    private static final String EMAIL = "a@bitamin.kr";
    private static final String KEY = AuthService.REFRESH_KEY_PREFIX + EMAIL;

    private final Map<String, String> redis = new HashMap<>();
    private RedisClient redisClient;
    private TokenBlacklist blacklist;
    private MemberRepository memberRepository;
    private PasswordEncoder passwordEncoder;
    private JwtProvider jwtProvider;
    private AuthService authService;
    private Member member;

    @BeforeEach
    void setUp() {
        jwtProvider = new JwtProvider();
        ReflectionTestUtils.setField(jwtProvider, "secretKey", "test-secret-test-secret-test-secret-1234");
        ReflectionTestUtils.setField(jwtProvider, "accessTKExpirationTime", 60_000L);
        ReflectionTestUtils.setField(jwtProvider, "refreshTKExpirationTime", 120_000L);
        jwtProvider.init();

        // Redis는 Map으로 흉내
        redisClient = mock(RedisClient.class);
        doAnswer(inv -> redis.put(inv.getArgument(0), inv.getArgument(1)))
                .when(redisClient).setValue(anyString(), anyString(), any(Duration.class));
        doAnswer(inv -> redis.remove(inv.<String>getArgument(0))).when(redisClient).deleteValue(anyString());
        when(redisClient.getValue(anyString())).thenAnswer(inv -> redis.getOrDefault(inv.<String>getArgument(0), ""));

        blacklist = mock(TokenBlacklist.class);
        memberRepository = mock(MemberRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        authService = new AuthService(jwtProvider, redisClient, blacklist, passwordEncoder, memberRepository);
        when(passwordEncoder.encode(anyString())).thenReturn("dummy-hash");
        authService.initDummyHash();

        member = Member.builder().memberId(1L).email(EMAIL).username("minji").password("enc")
                .role(Role.MEMBER).status(Status.APPROVED).build();
        when(memberRepository.findByUsername("minji")).thenReturn(Optional.of(member));
        when(memberRepository.findByEmail(EMAIL)).thenReturn(Optional.of(member));
        when(passwordEncoder.matches("pw", "enc")).thenReturn(true);
    }

    @Test
    void unknownUsername_andWrongPassword_getSameError() {
        assertThatThrownBy(() -> authService.login(new LoginRequestDto("nobody", "pw")))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        assertThatThrownBy(() -> authService.login(new LoginRequestDto("minji", "wrong")))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        // 없는 아이디도 비밀번호 비교를 한 번 수행(응답 시간 차이 방지)
        verify(passwordEncoder).matches("pw", "dummy-hash");
    }

    @Test
    void approvalStatus_isRevealedOnlyAfterCorrectPassword() {
        member.setStatus(Status.PENDING);
        assertThatThrownBy(() -> authService.login(new LoginRequestDto("minji", "wrong")))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        assertThatThrownBy(() -> authService.login(new LoginRequestDto("minji", "pw")))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.UNAPPROVED_USER);

        member.setStatus(Status.REJECTED);
        assertThatThrownBy(() -> authService.login(new LoginRequestDto("minji", "pw")))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.REJECTED_USER);
    }

    @Test
    void login_storesRefreshTokenUnderEmailKey() {
        LoginResult result = authService.login(new LoginRequestDto("minji", "pw"));

        assertThat(redis.get(KEY)).isEqualTo(result.refreshToken());
        assertThat(result.user().token()).isNotBlank();
        verify(redisClient).setValue(eq(KEY), anyString(), eq(Duration.ofMillis(120_000L)));
    }

    @Test
    void reissue_rotatesRefreshToken() {
        String oldRefresh = authService.login(new LoginRequestDto("minji", "pw")).refreshToken();

        TokenPair next = authService.reissue(oldRefresh);

        assertThat(next.refreshToken()).isNotEqualTo(oldRefresh);
        assertThat(redis.get(KEY)).isEqualTo(next.refreshToken());
        assertThat(jwtProvider.validateAccessToken(next.accessToken()).getSubject()).isEqualTo(EMAIL);
    }

    @Test
    void reusedOldRefreshToken_revokesSession() {
        String oldRefresh = authService.login(new LoginRequestDto("minji", "pw")).refreshToken();
        authService.reissue(oldRefresh);

        assertThatThrownBy(() -> authService.reissue(oldRefresh))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
        assertThat(redis).doesNotContainKey(KEY); // 새 토큰도 함께 무효화
    }

    @Test
    void reissue_rejectsMissingAccessTokenOrUnapprovedMember() {
        assertThatThrownBy(() -> authService.reissue(null)).isInstanceOf(CustomException.class);

        String access = authService.login(new LoginRequestDto("minji", "pw")).user().token();
        assertThatThrownBy(() -> authService.reissue(access)).isInstanceOf(CustomException.class);

        String refresh = redis.get(KEY);
        member.setStatus(Status.PENDING);
        assertThatThrownBy(() -> authService.reissue(refresh))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
        assertThat(redis).doesNotContainKey(KEY);
    }

    @Test
    void logout_deletesRefreshTokenAndBlacklistsAccessToken() {
        String access = authService.login(new LoginRequestDto("minji", "pw")).user().token();

        authService.logout(access);

        assertThat(redis).doesNotContainKey(KEY);
        verify(blacklist).add(eq(access), longThat(ms -> ms > 0 && ms <= 60_000L));
    }

    @Test
    void logout_withoutValidToken_isNoOp() {
        authService.logout(null);
        authService.logout("garbage");
        verifyNoInteractions(blacklist);
    }
}
