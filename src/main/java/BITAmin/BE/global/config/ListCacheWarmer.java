package BITAmin.BE.global.config;

import BITAmin.BE.member.service.MemberService;
import BITAmin.BE.project.service.ProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 멤버·프로젝트 목록 캐시를 앱 시작 직후 채우고 5분마다 새로 채웁니다.
 * 캐시가 비는 순간이 없어 첫 방문자도 DB를 기다리지 않습니다(만료 10분보다 짧은 주기).
 */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class ListCacheWarmer {

    private final MemberService memberService;
    private final ProjectService projectService;

    @EventListener(ApplicationReadyEvent.class)
    public void warmOnStartup() {
        refresh();
    }

    @Scheduled(initialDelayString = "PT5M", fixedDelayString = "PT5M")
    public void refresh() {
        try {
            memberService.refreshMemberIntro();
            projectService.refreshAllProjects();
        } catch (Exception e) {
            log.warn("목록 캐시 갱신 실패", e);
        }
    }
}
