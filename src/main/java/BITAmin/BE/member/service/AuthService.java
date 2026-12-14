package BITAmin.BE.member.service;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.global.security.JwtProvider;
import BITAmin.BE.global.security.TokenBlacklist;
import BITAmin.BE.global.util.RedisClient;
import BITAmin.BE.member.dto.auth.LoginRequestDto;
import BITAmin.BE.member.dto.auth.LoginResult;
import BITAmin.BE.member.dto.auth.SignupReqeustDto;
import BITAmin.BE.member.dto.auth.TokenPair;
import BITAmin.BE.member.dto.auth.UserResponseDto;
import BITAmin.BE.member.entity.Member;
import BITAmin.BE.member.enums.Status;
import BITAmin.BE.member.repository.MemberRepository;
import io.jsonwebtoken.Claims;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {
    /** Redis 키는 토큰 subject(email) 기준으로 통일 */
    public static final String REFRESH_KEY_PREFIX = "RefreshToken:";

    private final JwtProvider jwtProvider;
    private final RedisClient redisClient;
    private final TokenBlacklist tokenBlacklist;
    private final PasswordEncoder passwordEncoder;
    private final MemberRepository memberRepository;

    /** 없는 아이디로 로그인할 때 비교할 해시. 실제 인코더로 만들어야 비교 시간이 같아진다 */
    private String dummyHash;

    @PostConstruct
    void initDummyHash() {
        dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    /**
     * DB에 User 정보 저장 + token 발급
     * @param dto
     */
    public void signup(SignupReqeustDto dto){
        String encodedPassword = passwordEncoder.encode(dto.password());
        Member member=dto.toEntity(encodedPassword);
        member.setStatusPending();
        memberRepository.save(member);
    }

    /**
     * 비밀번호 확인 → 승인 상태 확인 순서.
     * 아이디 없음·비밀번호 틀림은 같은 오류(INVALID_CREDENTIALS)로 응답해 가입 여부가 드러나지 않게 한다.
     * 승인 상태는 비밀번호가 맞은 뒤에만 알려준다.
     */
    public LoginResult login(LoginRequestDto dto){
        Member member = memberRepository.findByUsername(dto.username()).orElse(null);
        if (member == null) {
            // 아이디가 없을 때도 비밀번호 비교 시간만큼 걸리게 해 응답 시간으로 가입 여부를 알 수 없게 한다
            passwordEncoder.matches(dto.password(), dummyHash);
            throw new CustomException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (!passwordEncoder.matches(dto.password(), member.getPassword())) {
            throw new CustomException(ErrorCode.INVALID_CREDENTIALS);
        }
        validateMember(member);
        TokenPair tokens = issueTokens(member);
        return new LoginResult(UserResponseDto.from(member, tokens.accessToken()), tokens.refreshToken());
    }

    /**
     * refresh 토큰으로 access·refresh 토큰을 모두 새로 발급한다(rotation).
     * Redis에 저장된 최신 refresh 토큰과 다르면 탈취된 토큰의 재사용으로 보고 저장값을 지워 강제 로그아웃한다.
     */
    public TokenPair reissue(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        Claims claims = jwtProvider.validateRefreshToken(refreshToken);
        String email = claims.getSubject();
        String key = REFRESH_KEY_PREFIX + email;

        String saved = redisClient.getValue(key);
        if (!refreshToken.equals(saved)) {
            if (!saved.isEmpty()) {
                log.warn("refresh 토큰 재사용 감지, 저장된 토큰 폐기: {}", email);
                redisClient.deleteValue(key);
            }
            throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        Member member = memberRepository.findByEmail(email)
                .orElseThrow(() -> new CustomException(ErrorCode.INVALID_REFRESH_TOKEN));
        if (member.getStatus() != Status.APPROVED) {
            redisClient.deleteValue(key);
            throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        return issueTokens(member);
    }

    /**
     * refresh 토큰 삭제 + access 토큰을 남은 수명 동안 블랙리스트에 등록.
     * 토큰이 없거나 이미 만료·변조된 경우에도 로그아웃은 성공으로 처리한다(쿠키 삭제는 컨트롤러가 함).
     */
    public void logout(String accessToken) {
        if (accessToken == null) {
            return;
        }
        Claims claims;
        try {
            claims = jwtProvider.validateAccessToken(accessToken);
        } catch (CustomException e) {
            return;
        }
        redisClient.deleteValue(REFRESH_KEY_PREFIX + claims.getSubject());
        tokenBlacklist.add(accessToken, jwtProvider.getRemainingMillis(claims));
    }

    public void validateMember(Member member){
        Status status = member.getStatus();
        if(status == Status.PENDING){
            throw new CustomException(ErrorCode.UNAPPROVED_USER);
        }
        if(status!=Status.APPROVED){
            throw new CustomException(ErrorCode.REJECTED_USER);
        }
    }

    private TokenPair issueTokens(Member member) {
        String accessToken = jwtProvider.createAccessToken(member);
        String refreshToken = jwtProvider.createRefreshToken(member);
        redisClient.setValue(REFRESH_KEY_PREFIX + member.getEmail(), refreshToken,
                Duration.ofMillis(jwtProvider.getRefreshExpirationMillis()));
        return new TokenPair(accessToken, refreshToken);
    }
}
