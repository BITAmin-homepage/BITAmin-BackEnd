package BITAmin.BE.project.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class S3ServiceTest {

    private final S3Client s3 = mock(S3Client.class);
    private final S3Presigner presigner = S3Presigner.builder()
            .region(Region.AP_NORTHEAST_2)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("AKIATEST", "secret")))
            .build();
    private final S3Service service = new S3Service(s3, presigner);

    S3ServiceTest() {
        ReflectionTestUtils.setField(service, "bucketName", "bucket");
    }

    @Test
    void thumbnailUpload_storesResizedImage_withCacheControl() throws Exception {
        BufferedImage img = new BufferedImage(1800, 900, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bytes);
        MockMultipartFile file = new MockMultipartFile("file", "t.png", "image/png", bytes.toByteArray());

        String url = service.uploadFile(file, "thumbnail");

        ArgumentCaptor<PutObjectRequest> req = ArgumentCaptor.forClass(PutObjectRequest.class);
        ArgumentCaptor<RequestBody> body = ArgumentCaptor.forClass(RequestBody.class);
        verify(s3).putObject(req.capture(), body.capture());
        assertThat(req.getValue().cacheControl()).isEqualTo(S3Service.CACHE_CONTROL);
        assertThat(req.getValue().contentType()).isEqualTo("image/png");
        assertThat(body.getValue().optionalContentLength().orElseThrow()).isLessThan((long) bytes.size());
        assertThat(url).startsWith("https://bucket.s3.amazonaws.com/thumbnail/");
    }

    @Test
    void pptUpload_isNotResized() {
        MockMultipartFile file = new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[]{1, 2, 3});

        service.uploadFile(file, "ppt");

        ArgumentCaptor<PutObjectRequest> req = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3).putObject(req.capture(), any(RequestBody.class));
        assertThat(req.getValue().contentType()).isEqualTo("application/pdf");
        assertThat(req.getValue().cacheControl()).isEqualTo(S3Service.CACHE_CONTROL);
    }

    @Test
    void presignedPut_signsSizeTypeAndCacheControl() {
        String url = service.presignPut("ppt/abc-a.pdf", "application/pdf", 12345L);

        assertThat(url).startsWith("https://bucket.s3.ap-northeast-2.amazonaws.com/ppt/abc-a.pdf?");
        assertThat(url).contains("X-Amz-Expires=600");
        assertThat(url).containsPattern("X-Amz-SignedHeaders=[^&]*cache-control");
        assertThat(url).containsPattern("X-Amz-SignedHeaders=[^&]*content-length");
        assertThat(url).containsPattern("X-Amz-SignedHeaders=[^&]*content-type");
    }

    @Test
    void profileUpload_isResizedTo240() throws Exception {
        BufferedImage img = new BufferedImage(2000, 2000, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bytes);
        MockMultipartFile file = new MockMultipartFile("file", "me.png", "image/png", bytes.toByteArray());

        String url = service.uploadProfileImage(file, 9L);

        ArgumentCaptor<RequestBody> body = ArgumentCaptor.forClass(RequestBody.class);
        verify(s3).putObject(any(PutObjectRequest.class), body.capture());
        BufferedImage stored = ImageIO.read(body.getValue().contentStreamProvider().newStream());
        assertThat(stored.getWidth()).isEqualTo(240);
        assertThat(url).startsWith("https://bucket.s3.amazonaws.com/profile/9/");
    }

    @Test
    void keyOf_acceptsBothUrlForms_rejectsOthers() {
        assertThat(service.keyOf("https://bucket.s3.amazonaws.com/profile/1/a.png")).isEqualTo("profile/1/a.png");
        assertThat(service.keyOf("https://bucket.s3.ap-northeast-2.amazonaws.com/pdf/b.pdf")).isEqualTo("pdf/b.pdf");
        assertThat(service.keyOf("https://cdn.example.net/x.png")).isNull();
        assertThat(service.keyOf(null)).isNull();
    }
}
