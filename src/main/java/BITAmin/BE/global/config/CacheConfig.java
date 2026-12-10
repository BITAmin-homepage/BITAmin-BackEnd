package BITAmin.BE.global.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 공개 목록 API(멤버 소개, 프로젝트 목록) 응답을 서버 메모리에 캐시합니다.
 * 수정·삭제 API에서 캐시를 비우고, DB를 직접 고친 경우를 대비해 10분 뒤 만료합니다.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String MEMBER_INTRO = "memberIntro";
    public static final String PROJECT_LIST = "projectList";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager(MEMBER_INTRO, PROJECT_LIST);
        manager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMinutes(10))
                .maximumSize(100));
        return manager;
    }
}
