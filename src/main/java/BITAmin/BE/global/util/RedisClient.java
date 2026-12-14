package BITAmin.BE.global.util;


import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@RequiredArgsConstructor
public class RedisClient {
    private final RedisTemplate<String, Object> redisTemplate;

    /** timeout 단위: 분 */
    public void setValue(String key, String value, Long timeout) {
        setValue(key, value, Duration.ofMinutes(timeout));
    }

    public void setValue(String key, String value, Duration ttl) {
        ValueOperations<String, Object> values = redisTemplate.opsForValue();
        values.set(key, value, ttl);
    }

    public void deleteValue(String key) {
        redisTemplate.delete(key);
    }

    public boolean hasKey(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    public String getValue(String key) {
        Object value = redisTemplate.opsForValue().get(key);
        return value == null ? "" : value.toString();
    }
}
