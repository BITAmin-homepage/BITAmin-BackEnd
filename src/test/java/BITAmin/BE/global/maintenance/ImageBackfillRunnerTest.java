package BITAmin.BE.global.maintenance;

import BITAmin.BE.member.entity.Member;
import BITAmin.BE.member.repository.AgedMemberRepository;
import BITAmin.BE.member.repository.MemberRepository;
import BITAmin.BE.project.entity.Project;
import BITAmin.BE.project.repository.ProjectRepository;
import BITAmin.BE.project.service.S3Service;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ImageBackfillRunnerTest {

    private final MemberRepository members = mock(MemberRepository.class);
    private final AgedMemberRepository aged = mock(AgedMemberRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final S3Service s3 = mock(S3Service.class);
    private final ImageBackfillRunner runner =
            new ImageBackfillRunner(members, aged, projects, s3, new ConcurrentMapCacheManager());

    private static byte[] png(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < w; x += 7) for (int y = 0; y < h; y += 5) img.setRGB(x, y, (x * 31 + y * 17) & 0xFFFFFF);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void largeProfile_isResizedToNewKey_andDbUpdated() throws Exception {
        Member m = new Member();
        m.setImage("https://b.s3.amazonaws.com/profile/3/big.png");
        when(members.findAll()).thenReturn(List.of(m));
        when(aged.findAll()).thenReturn(List.of());
        when(projects.findAll()).thenReturn(List.of());
        when(s3.keyOf(m.getImage())).thenReturn("profile/3/big.png");
        when(s3.objectSize("profile/3/big.png")).thenReturn(900_000L);
        when(s3.downloadBytes("profile/3/big.png")).thenReturn(png(1600, 1600));
        when(s3.toUrl(anyString())).thenAnswer(i -> "https://b.s3.amazonaws.com/" + i.getArgument(0));

        assertThat(runner.run()).isEqualTo(1);

        verify(s3).putBytes(argThat(k -> k.startsWith("profile/3/") && k.endsWith("-w240.png")), any(), eq("image/png"));
        assertThat(m.getImage()).matches("https://b\\.s3\\.amazonaws\\.com/profile/3/.+-w240\\.png");
        verify(members).save(m);
        verify(s3, never()).deleteObject(anyString());
    }

    @Test
    void alreadyResizedOrSmallOrForeign_areSkipped() {
        Project resized = Project.builder().projectId(1L).thumbnail("https://b.s3.amazonaws.com/thumbnail/x-w600.jpg").build();
        Project small = Project.builder().projectId(2L).thumbnail("https://b.s3.amazonaws.com/thumbnail/s.png").build();
        Project foreign = Project.builder().projectId(3L).thumbnail("https://other.com/a.png").build();
        when(members.findAll()).thenReturn(List.of());
        when(aged.findAll()).thenReturn(List.of());
        when(projects.findAll()).thenReturn(List.of(resized, small, foreign));
        when(s3.keyOf(resized.getThumbnail())).thenReturn("thumbnail/x-w600.jpg");
        when(s3.keyOf(small.getThumbnail())).thenReturn("thumbnail/s.png");
        when(s3.objectSize("thumbnail/s.png")).thenReturn(50_000L);

        assertThat(runner.run()).isZero();

        verify(s3, never()).downloadBytes(anyString());
        verify(projects, never()).save(any());
    }

    @Test
    void s3Failure_skipsItem_withoutStopping() {
        Member m = new Member();
        m.setImage("https://b.s3.amazonaws.com/profile/4/gone.png");
        when(members.findAll()).thenReturn(List.of(m));
        when(aged.findAll()).thenReturn(List.of());
        when(projects.findAll()).thenReturn(List.of());
        when(s3.keyOf(m.getImage())).thenReturn("profile/4/gone.png");
        when(s3.objectSize("profile/4/gone.png")).thenThrow(new RuntimeException("404"));

        assertThat(runner.run()).isZero();
        assertThat(m.getImage()).endsWith("gone.png");
    }
}
