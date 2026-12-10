package BITAmin.BE.project.dto;

import java.util.Map;

/**
 * @param uploadUrl 브라우저가 PUT으로 파일을 보낼 주소(10분 유효)
 * @param headers   PUT 요청에 그대로 넣어야 하는 헤더. 서명에 포함되어 빠지면 S3가 거절합니다.
 */
public record UploadUrlResponse(
        String uploadUrl,
        String key,
        String fileUrl,
        Map<String, String> headers
) {}
