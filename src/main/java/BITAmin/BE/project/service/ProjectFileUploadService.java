package BITAmin.BE.project.service;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;

/**
 * 서버 경유(multipart) 프로젝트 파일 업로드. ProjectController.uploadFile에서 분리.
 * 새 업로드는 DirectUploadService(Presigned URL) 사용 → FE 전환 완료 후 이 경로 삭제 예정(#32).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectFileUploadService {

    static final long PPT_PDF_MAX_BYTES = 10L * 1024 * 1024;

    private final S3Service s3Service;
    private final ProjectService projectService;
    private final PdfGhostscriptService pdfGhostscriptService;

    /**
     * 썸네일·10MB 이하 파일은 그대로 업로드, 10MB 초과 PDF는 압축 후 업로드.
     * @return 업로드된 파일 주소
     */
    public String upload(MultipartFile file, String type, Long projectId) {
        try {
            String url;
            if (type != null && type.startsWith("thumbnail")) {
                url = s3Service.uploadFile(file, type);
            } else if (file.getSize() > PPT_PDF_MAX_BYTES && isPdfUpload(file)) {
                url = uploadCompressedPdf(file);
            } else {
                url = s3Service.uploadFile(file, type);
            }
            projectService.saveUrl(type, url, projectId);
            return url;
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.error("프로젝트 파일 업로드 실패 type={} projectId={}", type, projectId, e);
            throw new CustomException(ErrorCode.FILE_UPLOAD_FAILED);
        }
    }

    private String uploadCompressedPdf(MultipartFile file) throws Exception {
        File tempPdf = File.createTempFile("upload-", ".pdf");
        File toUpload = null;
        try {
            file.transferTo(tempPdf);
            toUpload = pdfGhostscriptService.shrinkPdfIfOverLimit(tempPdf, PPT_PDF_MAX_BYTES);
            return s3Service.uploadPdf(toUpload);
        } finally {
            deleteQuietly(toUpload);
            deleteQuietly(tempPdf);
        }
    }

    private static void deleteQuietly(File f) {
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    private static boolean isPdfUpload(MultipartFile file) {
        String ct = file.getContentType();
        if (ct != null && ct.equalsIgnoreCase("application/pdf")) {
            return true;
        }
        String name = file.getOriginalFilename();
        return name != null && name.toLowerCase().endsWith(".pdf");
    }
}
