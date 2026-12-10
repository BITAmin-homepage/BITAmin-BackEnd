package BITAmin.BE.project.dto;

/**
 * @param type     기존 업로드 API와 같은 값(thumbnail, ppt, pdf 또는 MIME 타입)
 * @param size     파일 크기(바이트). 업로드 주소에 서명되어 다른 크기는 S3가 거절합니다.
 */
public record UploadUrlRequest(
        Long projectId,
        String type,
        String fileName,
        String contentType,
        Long size
) {}
