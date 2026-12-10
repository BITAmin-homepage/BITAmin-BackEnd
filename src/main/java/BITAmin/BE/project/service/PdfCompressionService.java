package BITAmin.BE.project.service;

import BITAmin.BE.global.config.AsyncConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.File;

/** 직접 업로드된 큰 PDF를 요청과 별도로 압축하고, 압축본으로 프로젝트 URL을 바꿉니다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PdfCompressionService {

    private final S3Service s3Service;
    private final PdfGhostscriptService pdfGhostscriptService;
    private final ProjectService projectService;

    @Async(AsyncConfig.PDF_EXECUTOR)
    public void compressAndReplace(Long projectId, String originalKey, long maxBytes) {
        File original = null;
        File compressed = null;
        try {
            original = File.createTempFile("direct-", ".pdf");
            s3Service.downloadToFile(originalKey, original);
            compressed = pdfGhostscriptService.shrinkPdfIfOverLimit(original, maxBytes);
            if (compressed == null || compressed.equals(original) || compressed.length() >= original.length()) {
                log.info("PDF 압축 결과가 원본보다 작지 않아 원본 유지 key={}", originalKey);
                return;
            }
            String newUrl = s3Service.uploadPdf(compressed);
            String originalUrl = s3Service.toUrl(originalKey);
            if (projectService.replacePptIfUnchanged(projectId, originalUrl, newUrl)) {
                s3Service.deleteObject(originalKey);
                log.info("PDF 압축본으로 교체 projectId={} {} -> {} bytes", projectId, original.length(), compressed.length());
            } else {
                s3Service.deleteObject(newUrl.substring(newUrl.indexOf(".com/") + 5));
                log.info("압축 중 다른 파일로 바뀌어 압축본 폐기 projectId={}", projectId);
            }
        } catch (Exception e) {
            log.warn("PDF 백그라운드 압축 실패, 원본 유지 projectId={} key={}", projectId, originalKey, e);
        } finally {
            deleteQuietly(compressed);
            deleteQuietly(original);
        }
    }

    private static void deleteQuietly(File f) {
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }
}
