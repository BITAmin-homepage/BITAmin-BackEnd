package BITAmin.BE.global.security;

import BITAmin.BE.global.util.RedisClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** 로그아웃한 access 토큰을 남은 수명 동안 Redis에 보관해 다시 쓰지 못하게 한다. */
@Component
@RequiredArgsConstructor
public class TokenBlacklist {
    public static final String KEY_PREFIX = "BlacklistToken:";

    private final RedisClient redisClient;

    public void add(String accessToken, long remainingMillis) {
        if (remainingMillis <= 0) {
            return;
        }
        redisClient.setValue(KEY_PREFIX + JwtProvider.hash(accessToken), "logout", Duration.ofMillis(remainingMillis));
    }

    public boolean contains(String accessToken) {
        return redisClient.hasKey(KEY_PREFIX + JwtProvider.hash(accessToken));
    }
}
