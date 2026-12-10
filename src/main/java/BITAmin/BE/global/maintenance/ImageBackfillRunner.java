package BITAmin.BE.global.maintenance;

import BITAmin.BE.global.config.CacheConfig;
import BITAmin.BE.global.util.ImageResizer;
import BITAmin.BE.member.entity.AgedMember;
import BITAmin.BE.member.entity.Member;
import BITAmin.BE.member.repository.AgedMemberRepository;
import BITAmin.BE.member.repository.MemberRepository;
import BITAmin.BE.project.entity.Project;
import BITAmin.BE.project.repository.ProjectRepository;
import BITAmin.BE.project.service.S3Service;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 이미 올라간 프로필 사진·프로젝트 썸네일을 화면 크기에 맞게 줄입니다(앱 시작 후 백그라운드에서 한 번).
 * 원본은 지우지 않고 줄인 파일을 새 키로 올린 뒤 DB 주소만 바꿉니다.
 * 이미 줄인 파일(키가 -w숫자.확장자로 끝남)과 작은 파일은 건너뛰므로 여러 번 돌아도 안전합니다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "IMAGE_BACKFILL_ENABLED", havingValue = "true")
public class ImageBackfillRunner {

    static final long MIN_BYTES = 200 * 1024;
    private static final Pattern RESIZED_KEY = Pattern.compile(".*-w\\d+\\.[A-Za-z]+$");

    private final MemberRepository memberRepository;
    private final AgedMemberRepository agedMemberRepository;
    private final ProjectRepository projectRepository;
    private final S3Service s3Service;
    private final CacheManager cacheManager;

    @EventListener(ApplicationReadyEvent.class)
    public void startInBackground() {
        Thread thread = new Thread(this::run, "image-backfill");
        thread.setDaemon(true);
        thread.start();
    }

    int run() {
        int changed = 0;
        try {
            for (Member m : memberRepository.findAll()) {
                String url = shrink(m.getImage(), ImageResizer.PROFILE_MAX_WIDTH);
                if (url != null) {
                    m.setImage(url);
                    memberRepository.save(m);
                    changed++;
                }
            }
            for (AgedMember a : agedMemberRepository.findAll()) {
                String url = shrink(a.getImage(), ImageResizer.PROFILE_MAX_WIDTH);
                if (url != null) {
                    a.setImage(url);
                    agedMemberRepository.save(a);
                    changed++;
                }
            }
            for (Project p : projectRepository.findAll()) {
                String url = shrink(p.getThumbnail(), ImageResizer.THUMBNAIL_MAX_WIDTH);
                if (url != null) {
                    p.setThumbnail(url);
                    projectRepository.save(p);
                    changed++;
                }
            }
        } catch (Exception e) {
            log.warn("이미지 일괄 축소 중단", e);
        }
        if (changed > 0) {
            for (String name : new String[]{CacheConfig.MEMBER_INTRO, CacheConfig.PROJECT_LIST}) {
                Cache cache = cacheManager.getCache(name);
                if (cache != null) {
                    cache.clear();
                }
            }
        }
        log.info("이미지 일괄 축소 완료: {}개 변경", changed);
        return changed;
    }

    /** 줄인 파일의 주소. 줄일 필요가 없거나 실패하면 null. */
    String shrink(String url, int maxWidth) {
        String key = s3Service.keyOf(url);
        if (key == null || RESIZED_KEY.matcher(key).matches()) {
            return null;
        }
        try {
            if (s3Service.objectSize(key) <= MIN_BYTES) {
                return null;
            }
            Optional<ImageResizer.Resized> resized = ImageResizer.shrinkToWidth(s3Service.downloadBytes(key), maxWidth);
            if (resized.isEmpty()) {
                return null;
            }
            String dir = key.contains("/") ? key.substring(0, key.lastIndexOf('/') + 1) : "";
            String format = resized.get().formatName();
            String newKey = dir + UUID.randomUUID() + "-w" + maxWidth + "." + ("jpeg".equals(format) ? "jpg" : format);
            s3Service.putBytes(newKey, resized.get().bytes(), "image/" + format);
            return s3Service.toUrl(newKey);
        } catch (Exception e) {
            log.warn("이미지 축소 건너뜀 key={} ({})", key, e.toString());
            return null;
        }
    }
}
