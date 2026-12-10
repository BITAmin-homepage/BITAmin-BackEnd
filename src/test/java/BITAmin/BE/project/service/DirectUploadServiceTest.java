package BITAmin.BE.project.service;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.project.dto.UploadCompleteRequest;
import BITAmin.BE.project.dto.UploadUrlRequest;
import BITAmin.BE.project.dto.UploadUrlResponse;
import BITAmin.BE.project.repository.ProjectRepository;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DirectUploadServiceTest {

    private final S3Service s3 = mock(S3Service.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final ProjectRepository repo = mock(ProjectRepository.class);
    private final PdfCompressionService compression = mock(PdfCompressionService.class);
    private final DirectUploadService service = new DirectUploadService(s3, projectService, repo, compression);

    DirectUploadServiceTest() {
        when(s3.toUrl(anyString())).thenAnswer(inv -> "https://bucket.s3.amazonaws.com/" + inv.getArgument(0));
    }

    @Test
    void uploadUrl_usesFolderByType_andSanitizesName() {
        when(repo.existsById(1L)).thenReturn(true);
        when(s3.presignPut(anyString(), eq("application/pdf"), eq(100L))).thenReturn("https://signed");
        when(s3.presignHeaders("application/pdf")).thenReturn(Map.of("Content-Type", "application/pdf"));

        UploadUrlResponse res = service.createUploadUrl(
                new UploadUrlRequest(1L, "ppt", "../../발표 자료?.pdf", "application/pdf", 100L));

        assertThat(res.key()).startsWith("ppt/").endsWith("-발표_자료_.pdf").doesNotContain("..");
        assertThat(res.uploadUrl()).isEqualTo("https://signed");
        assertThat(res.fileUrl()).isEqualTo("https://bucket.s3.amazonaws.com/" + res.key());
    }

    @Test
    void uploadUrl_rejectsTooLargeOrUnknownProject() {
        assertThatThrownBy(() -> service.createUploadUrl(
                new UploadUrlRequest(1L, "ppt", "a.pdf", "application/pdf", DirectUploadService.MAX_UPLOAD_BYTES + 1)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_UPLOAD_REQUEST);

        when(repo.existsById(9L)).thenReturn(false);
        assertThatThrownBy(() -> service.createUploadUrl(
                new UploadUrlRequest(9L, "ppt", "a.pdf", "application/pdf", 10L)))
                .extracting(e -> ((CustomException) e).getErrorCode()).isEqualTo(ErrorCode.DB_NOT_FOUND);
    }

    @Test
    void complete_rejectsKeysOutsideTheTypeFolder() {
        for (String key : new String[]{"profile/1/x.png", "ppt/../profile/x", "/ppt/x.pdf", "ppt/", null}) {
            assertThatThrownBy(() -> service.completeUpload(new UploadCompleteRequest(1L, "ppt", key)))
                    .isInstanceOf(CustomException.class);
        }
        assertThatThrownBy(() -> service.completeUpload(new UploadCompleteRequest(1L, "thumbnail", "ppt/a.pdf")))
                .isInstanceOf(CustomException.class);
        verifyNoInteractions(projectService);
    }

    @Test
    void complete_smallPdf_savesUrl_withoutCompression() {
        when(s3.objectSize("ppt/u-a.pdf")).thenReturn(DirectUploadService.PDF_COMPRESS_THRESHOLD);

        String url = service.completeUpload(new UploadCompleteRequest(1L, "ppt", "ppt/u-a.pdf"));

        assertThat(url).isEqualTo("https://bucket.s3.amazonaws.com/ppt/u-a.pdf");
        verify(projectService).saveUrl("ppt", url, 1L);
        verifyNoInteractions(compression);
    }

    @Test
    void complete_largePdf_savesOriginal_thenCompressesInBackground() {
        when(s3.objectSize("ppt/u-a.pdf")).thenReturn(DirectUploadService.PDF_COMPRESS_THRESHOLD + 1);

        service.completeUpload(new UploadCompleteRequest(1L, "ppt", "ppt/u-a.pdf"));

        verify(projectService).saveUrl("ppt", "https://bucket.s3.amazonaws.com/ppt/u-a.pdf", 1L);
        verify(compression).compressAndReplace(1L, "ppt/u-a.pdf", DirectUploadService.PDF_COMPRESS_THRESHOLD);
    }

    @Test
    void complete_largePptx_isNotCompressed() {
        when(s3.objectSize("ppt/u-a.pptx")).thenReturn(50L * 1024 * 1024);
        service.completeUpload(new UploadCompleteRequest(1L, "ppt", "ppt/u-a.pptx"));
        verifyNoInteractions(compression);
    }

    @Test
    void complete_wideThumbnail_isReplacedByResizedCopy() throws Exception {
        BufferedImage img = new BufferedImage(1800, 900, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bytes);
        when(s3.objectSize("thumbnail/u-t.png")).thenReturn((long) bytes.size());
        when(s3.downloadBytes("thumbnail/u-t.png")).thenReturn(bytes.toByteArray());

        String url = service.completeUpload(new UploadCompleteRequest(1L, "thumbnail", "thumbnail/u-t.png"));

        assertThat(url).matches("https://bucket\\.s3\\.amazonaws\\.com/thumbnail/.+-w600\\.png");
        verify(s3).putBytes(startsWith("thumbnail/"), any(byte[].class), eq("image/png"));
        verify(s3).deleteObject("thumbnail/u-t.png");
        verify(projectService).saveUrl("thumbnail", url, 1L);
    }
}
