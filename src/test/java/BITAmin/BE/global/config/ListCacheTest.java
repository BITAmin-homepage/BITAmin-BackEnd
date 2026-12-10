package BITAmin.BE.global.config;

import BITAmin.BE.global.util.RedisClient;
import BITAmin.BE.member.dto.member.MemberIntro;
import BITAmin.BE.member.entity.Member;
import BITAmin.BE.member.enums.Status;
import BITAmin.BE.member.repository.AgedMemberRepository;
import BITAmin.BE.member.repository.MemberRepository;
import BITAmin.BE.member.service.MemberService;
import BITAmin.BE.project.entity.Project;
import BITAmin.BE.project.repository.ProjectRepository;
import BITAmin.BE.project.service.ProjectService;
import BITAmin.BE.project.service.S3Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 공개 목록 API 캐시가 걸리고, 수정 API에서 비워지는지 확인합니다. */
@SpringJUnitConfig({CacheConfig.class, MemberService.class, ProjectService.class, BITAmin.BE.global.util.CdnUrls.class})
class ListCacheTest {

    @Autowired MemberService memberService;
    @Autowired ProjectService projectService;
    @Autowired CacheManager cacheManager;

    @MockBean MemberRepository memberRepository;
    @MockBean AgedMemberRepository agedMemberRepository;
    @MockBean RedisClient redisClient;
    @MockBean S3Service s3Service;
    @MockBean ProjectRepository projectRepository;

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(n -> cacheManager.getCache(n).clear());
        clearInvocations(memberRepository, agedMemberRepository, projectRepository);
        when(memberRepository.findIntroByStatus(Status.APPROVED))
                .thenReturn(List.of(new MemberIntro(15L, "a", null, null, null, null)));
        when(agedMemberRepository.findAllIntro()).thenReturn(List.of());
        when(projectRepository.findListRows()).thenReturn(List.of(new BITAmin.BE.project.dto.ProjectListRow(1L, null, null, "p", "15기, 16기", null, null, null, null)));
    }

    @Test
    void memberIntro_isCached_andEvictedOnApprove() {
        memberService.getMemberIntroduce();
        memberService.getMemberIntroduce();
        verify(memberRepository, times(1)).findIntroByStatus(Status.APPROVED);

        when(memberRepository.findById(7L)).thenReturn(Optional.of(new Member()));
        memberService.approveMember(7L);

        memberService.getMemberIntroduce();
        verify(memberRepository, times(2)).findIntroByStatus(Status.APPROVED);
    }

    @Test
    void projectList_isCached_andEvictedOnSaveUrl() {
        projectService.getAllProjects();
        projectService.getAllProjects();
        verify(projectRepository, times(1)).findListRows();

        when(projectRepository.findById(1L)).thenReturn(Optional.of(new Project()));
        projectService.saveUrl("thumbnail", "https://x/y.png", 1L);

        projectService.getAllProjects();
        verify(projectRepository, times(2)).findListRows();
    }

    @Test
    void refresh_replacesCachedValue_soReadsNeverHitDb() {
        memberService.refreshMemberIntro();
        projectService.refreshAllProjects();
        clearInvocations(memberRepository, projectRepository);

        memberService.getMemberIntroduce();
        projectService.getAllProjects();

        verify(memberRepository, never()).findIntroByStatus(any());
        verify(projectRepository, never()).findListRows();
    }
}
