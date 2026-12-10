package BITAmin.BE.global.util;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * DB에 저장된 S3 주소를 응답할 때 CloudFront 주소로 바꿉니다.
 * DB에는 S3 주소를 그대로 두므로(삭제·교체 로직이 S3 주소를 비교함) 설정을 비우면 원래대로 돌아갑니다.
 */
@Component
public class CdnUrls {

    private final String baseUrl;
    private final List<String> s3Prefixes;

    public CdnUrls(@Value("${CDN_BASE_URL:}") String baseUrl,
                   @Value("${cloud.aws.s3.bucket:}") String bucket) {
        this.baseUrl = baseUrl == null || baseUrl.isBlank() ? "" : baseUrl.replaceAll("/+$", "") + "/";
        this.s3Prefixes = List.of(
                "https://" + bucket + ".s3.amazonaws.com/",
                "https://" + bucket + ".s3.ap-northeast-2.amazonaws.com/");
    }

    public String rewrite(String url) {
        if (baseUrl.isEmpty() || url == null) {
            return url;
        }
        for (String prefix : s3Prefixes) {
            if (url.startsWith(prefix)) {
                return baseUrl + url.substring(prefix.length());
            }
        }
        return url;
    }
}
