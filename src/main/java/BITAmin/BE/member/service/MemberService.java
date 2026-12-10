package BITAmin.BE.member.service;
import BITAmin.BE.member.dto.member.*;
import BITAmin.BE.member.enums.Status;
import BITAmin.BE.member.repository.AgedMemberRepository;
import BITAmin.BE.project.entity.Project;
import BITAmin.BE.project.service.S3Service;
import BITAmin.BE.global.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import BITAmin.BE.global.util.CdnUrls;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.transaction.annotation.Transactional;
import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.global.util.RedisClient;
import BITAmin.BE.member.enums.Role;
import BITAmin.BE.member.repository.MemberRepository;
import BITAmin.BE.member.entity.Member;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;


@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MemberService {
    private final MemberRepository memberRepository;
    private final AgedMemberRepository agedMemberRepository;
    private final RedisClient redisClient;
    private final S3Service s3Service;
    private final CdnUrls cdnUrls;

    public MemberInfoDto getMemberInfo(Long memberId){
        Member member = memberRepository.findByMemberId(memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.NOT_FOUND));
        return MemberInfoDto.fromEntity(member);
    }
    @Cacheable(CacheConfig.MEMBER_INTRO)
    public List<MemberIntro> getMemberIntroduce() {
        return loadMemberIntro();
    }

    /** 캐시를 새 값으로 채웁니다(ListCacheWarmer가 주기적으로 호출). 키는 getMemberIntroduce()와 같은 빈 키. */
    @CachePut(cacheNames = CacheConfig.MEMBER_INTRO, key = "T(org.springframework.cache.interceptor.SimpleKey).EMPTY")
    public List<MemberIntro> refreshMemberIntro() {
        return loadMemberIntro();
    }

    private List<MemberIntro> loadMemberIntro() {
        List<MemberIntro> normal = memberRepository.findIntroByStatus(Status.APPROVED);
        List<MemberIntro> aged = agedMemberRepository.findAllIntro();

        List<MemberIntro> all = new ArrayList<>(normal.size() + aged.size());
        all.addAll(normal);
        all.addAll(aged);
        return all.stream()
                .map(m -> new MemberIntro(m.cohort(), m.name(), m.link1(), m.link2(), m.depart(), cdnUrls.rewrite(m.image())))
                .toList();
    }
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MEMBER_INTRO, allEntries = true)
    public void updateMember(Long memberId, UpdateMemberRequestDto dto){
        Member member = memberRepository.findByMemberId(memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.NOT_FOUND));
        //MemberMapper 오류로 인한 수동 setter
        member.setName(dto.name());
        member.setGender(dto.gender());
        member.setBirthDate(dto.birthDate());
        member.setSchool(dto.school());
        member.setPhone(dto.phone());
        member.setEmail(dto.email());
        member.setCohort(dto.cohort());
        member.setRole(dto.role());
        member.setLink1(dto.link1());
        member.setLink2(dto.link2());
        member.setDepart(dto.depart());
        memberRepository.save(member);
    }
    public List<MemberInfoDto> getMembersByStatus(List<Status> statusList) {
        List<Member> members;
        if (statusList == null || statusList.isEmpty()) {
            members = memberRepository.findAll();
        } else {
            members = memberRepository.findByStatusIn(statusList);
        }
        return members.stream()
                .map(MemberInfoDto::fromEntity)
                .toList();
    }
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MEMBER_INTRO, allEntries = true)
    public void deleteMember(Long memberId){
        Member member = memberRepository.findByMemberId(memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.NOT_FOUND));
        memberRepository.delete(member);
        redisClient.deleteValue("RefreshToken:"+member.getUsername());
    }
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MEMBER_INTRO, allEntries = true)
    public void clearProfileImage(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.DB_NOT_FOUND));
        member.setImage(null);
        memberRepository.save(member);
    }
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MEMBER_INTRO, allEntries = true)
    public void approveMember(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.NOT_FOUND));
        member.setStatusApprove();
    }
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MEMBER_INTRO, allEntries = true)
    public void saveProfileUrl(String url, Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.NOT_FOUND));
        member.setImage(url);
        memberRepository.save(member);
    }
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MEMBER_INTRO, allEntries = true)
    public void deleteProfile(Long memberId){
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.NOT_FOUND));
        String prefix = "profile/" + memberId + "/";
        s3Service.deleteFolder(prefix);
        member.setImage(null);
        memberRepository.save(member);
    }


}
