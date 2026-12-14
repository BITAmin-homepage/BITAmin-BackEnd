package BITAmin.BE.global.security;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.member.entity.Member;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;

@Component
public class JwtProvider {
    public static final String TYPE_CLAIM = "typ";
    public static final String ACCESS_TYPE = "access";
    public static final String REFRESH_TYPE = "refresh";

    @Value("${jwt.secret}")
    private String secretKey;
    private Key key;

    /** access 토큰 수명(ms). 기본 7일: FE 재발급 처리 후 30분(1800000)으로 낮출 예정 */
    @Value("${jwt.access-expiration:604800000}")
    private long accessTKExpirationTime;
    /** refresh 토큰 수명(ms). 기본 30일 */
    @Value("${jwt.refresh-expiration:2592000000}")
    private long refreshTKExpirationTime;

    @PostConstruct
    public void init() {
        byte[] keyBytes = Base64.getEncoder().encode(secretKey.getBytes());
        this.key = Keys.hmacShaKeyFor(keyBytes);
    }

    public String createAccessToken(Member member) {
        return createToken(member, ACCESS_TYPE, accessTKExpirationTime);
    }

    public String createRefreshToken(Member member) {
        return createToken(member, REFRESH_TYPE, refreshTKExpirationTime);
    }

    public long getRefreshExpirationMillis() {
        return refreshTKExpirationTime;
    }

    public String extractAccessToken(HttpServletRequest request) {
        String bearer = request.getHeader("Authorization");
        if (bearer == null || !bearer.startsWith("Bearer ")) {
            return null;
        }
        return bearer.substring(7);
    }

    /**
     * access 토큰 검증. typ 클레임이 없는 토큰은 이 변경 전에 발급된 access 토큰이라 허용한다.
     */
    public Claims validateAccessToken(String token) {
        Claims claims = parse(token);
        Object type = claims.get(TYPE_CLAIM);
        if (type != null && !ACCESS_TYPE.equals(type)) {
            throw new CustomException(ErrorCode.INVALID_TOKEN);
        }
        return claims;
    }

    /** refresh 토큰 검증. 실패는 모두 INVALID_REFRESH_TOKEN(다시 로그인)으로 통일한다. */
    public Claims validateRefreshToken(String token) {
        try {
            Claims claims = parse(token);
            if (!REFRESH_TYPE.equals(claims.get(TYPE_CLAIM))) {
                throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
            }
            return claims;
        } catch (CustomException e) {
            throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
    }

    /** 토큰 만료까지 남은 시간(ms). 이미 만료됐으면 0 */
    public long getRemainingMillis(Claims claims) {
        return Math.max(0, claims.getExpiration().getTime() - System.currentTimeMillis());
    }

    /** 블랙리스트 키에 토큰 원문 대신 넣을 SHA-256 값 */
    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String createToken(Member member, String type, long lifetimeMillis) {
        Claims claims = Jwts.claims().setSubject(member.getEmail());
        claims.put("role", "ROLE_" + member.getRole());
        claims.put(TYPE_CLAIM, type);
        Date now = new Date();
        return Jwts.builder()
                .setClaims(claims)
                .setId(UUID.randomUUID().toString()) // 같은 초에 발급해도 토큰이 겹치지 않게
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + lifetimeMillis))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    private Claims parse(String token) {
        try {
            return Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (ExpiredJwtException e) {
            throw new CustomException(ErrorCode.TOKEN_EXPIRED);
        } catch (UnsupportedJwtException | MalformedJwtException | SignatureException | IllegalArgumentException e) {
            throw new CustomException(ErrorCode.INVALID_TOKEN);
        }
    }
}
