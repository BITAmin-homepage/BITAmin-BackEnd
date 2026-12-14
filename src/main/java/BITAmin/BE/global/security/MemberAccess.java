package BITAmin.BE.global.security;

import BITAmin.BE.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 본인 확인용. @PreAuthorize("hasRole('ADMIN') or @memberAccess.isSelf(#memberId)") 형태로 사용.
 * 토큰 subject(email)로 로그인 회원을 찾아 요청 대상 memberId와 비교한다.
 */
@Component("memberAccess")
@RequiredArgsConstructor
public class MemberAccess {
    private final MemberRepository memberRepository;

    public boolean isSelf(Long memberId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (memberId == null || auth == null || !auth.isAuthenticated()) {
            return false;
        }
        return memberRepository.findByEmail(auth.getName())
                .map(member -> memberId.equals(member.getMemberId()))
                .orElse(false);
    }
}
