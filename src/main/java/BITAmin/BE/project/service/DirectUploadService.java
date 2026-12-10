package BITAmin.BE.project.service;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.global.util.ImageResizer;
import BITAmin.BE.project.dto.UploadCompleteRequest;
import BITAmin.BE.project.dto.UploadUrlRequest;
import BITAmin.BE.project.dto.UploadUrlResponse;
import BITAmin.BE.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * 브라우저 → S3 직접 업로드.
 * 1) upload-url: 서명된 PUT 주소 발급  2) 브라우저가 S3에 PUT  3) upload-complete: 프로젝트에 연결
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DirectUploadService {

    static final long PDF_COMPRESS_THRESHOLD = 10L * 1024 * 1024;
    static final long MAX_UPLOAD_BYTES = 200L * 1024 * 1024;
    static final long MAX_THUMBNAIL_BYTES = 20L * 1024 * 1024;

    private final S3Service s3Service;
    private final ProjectService projectService;
    private final ProjectRepository projectRepository;
    private final PdfCompressionService pdfCompressionService;

    public UploadUrlResponse createUploadUrl(UploadUrlRequest req) {
        if (req == null || req.projectId() == null || isBlank(req.type()) || isBlank(req.fileName())
                || isBlank(req.contentType()) || req.size() == null
                || req.size() <= 0 || req.size() > MAX_UPLOAD_BYTES) {
            throw new CustomException(ErrorCode.INVALID_UPLOAD_REQUEST);
        }
        if (!projectRepository.existsById(req.projectId())) {
            throw new CustomException(ErrorCode.DB_NOT_FOUND);
        }
        String key = folderFor(req.type()) + "/" + UUID.randomUUID() + "-" + safeFileName(req.fileName());
        String url = s3Service.presignPut(key, req.contentType(), req.size());
        return new UploadUrlResponse(url, key, s3Service.toUrl(key), s3Service.presignHeaders(req.contentType()));
    }

    public String completeUpload(UploadCompleteRequest req) {
        if (req == null || req.projectId() == null || isBlank(req.type()) || !isValidKey(req.type(), req.key())) {
            throw new CustomException(ErrorCode.INVALID_UPLOAD_REQUEST);
        }
        long size = s3Service.objectSize(req.key());

        if (isThumbnail(req.type())) {
            String url = resizeThumbnailIfLarge(req.key(), size);
            projectService.saveUrl(req.type(), url, req.projectId());
            return url;
        }

        String url = s3Service.toUrl(req.key());
        projectService.saveUrl(req.type(), url, req.projectId());
        if (size > PDF_COMPRESS_THRESHOLD && req.key().toLowerCase().endsWith(".pdf")) {
            try {
                pdfCompressionService.compressAndReplace(req.projectId(), req.key(), PDF_COMPRESS_THRESHOLD);
            } catch (TaskRejectedException e) {
                log.warn("PDF 압축 대기열이 가득 차 원본 유지 key={}", req.key());
            }
        }
        return url;
    }

    private String resizeThumbnailIfLarge(String key, long size) {
        if (size > MAX_THUMBNAIL_BYTES) {
            return s3Service.toUrl(key);
        }
        try {
            Optional<ImageResizer.Resized> resized =
                    ImageResizer.shrinkToWidth(s3Service.downloadBytes(key), ImageResizer.THUMBNAIL_MAX_WIDTH);
            if (resized.isEmpty()) {
                return s3Service.toUrl(key);
            }
            String smallKey = "thumbnail/" + UUID.randomUUID() + "-w" + ImageResizer.THUMBNAIL_MAX_WIDTH
                    + "." + extension(resized.get().formatName());
            s3Service.putBytes(smallKey, resized.get().bytes(), "image/" + resized.get().formatName());
            s3Service.deleteObject(key);
            return s3Service.toUrl(smallKey);
        } catch (Exception e) {
            log.warn("썸네일 리사이즈 실패, 원본 사용 key={}", key, e);
            return s3Service.toUrl(key);
        }
    }

    static String folderFor(String type) {
        return isThumbnail(type) ? "thumbnail" : "ppt";
    }

    static boolean isValidKey(String type, String key) {
        if (isBlank(key) || key.contains("..") || key.startsWith("/")) {
            return false;
        }
        String prefix = folderFor(type) + "/";
        return key.startsWith(prefix) && key.length() > prefix.length();
    }

    static String safeFileName(String name) {
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[^A-Za-z0-9._\\-가-힣]", "_");
        if (base.length() > 100) {
            base = base.substring(base.length() - 100);
        }
        return base.isEmpty() ? "file" : base;
    }

    private static boolean isThumbnail(String type) {
        return type != null && type.startsWith("thumbnail");
    }

    private static String extension(String formatName) {
        return "jpeg".equals(formatName) ? "jpg" : formatName;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
