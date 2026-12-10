package BITAmin.BE.project.service;


import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.global.util.ImageResizer;
import com.amazonaws.services.s3.model.ObjectMetadata;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.io.File;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
@Slf4j
@Service
@RequiredArgsConstructor
public class S3Service {

    /** 키에 UUID가 들어가 같은 키를 덮어쓰지 않으므로 오래 캐시해도 안전합니다. */
    static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

    @Value("${cloud.aws.s3.bucket}")
    private String bucketName;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    static final Duration PRESIGN_TTL = Duration.ofMinutes(10);


    public String uploadFile(MultipartFile file, String folder) {

        try {
            String fileName = folder + "/" + UUID.randomUUID() + "-" + file.getOriginalFilename();
            if (folder != null && folder.startsWith("thumbnail")) {
                Optional<ImageResizer.Resized> resized =
                        ImageResizer.shrinkToWidth(file.getBytes(), ImageResizer.THUMBNAIL_MAX_WIDTH);
                if (resized.isPresent()) {
                    putBytes(fileName, resized.get().bytes(), "image/" + resized.get().formatName());
                    return toUrl(fileName);
                }
            }
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(fileName)
                    .contentType(file.getContentType())
                    .cacheControl(CACHE_CONTROL)
                    .build();
            s3Client.putObject(request,
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
            return toUrl(fileName);
        } catch (Exception e) {
            throw new CustomException(ErrorCode.FILE_UPLOAD_FAILED);
        }
    }

    public void putBytes(String key, byte[] bytes, String contentType) {
        s3Client.putObject(PutObjectRequest.builder()
                        .bucket(bucketName)
                        .key(key)
                        .contentType(contentType)
                        .cacheControl(CACHE_CONTROL)
                        .build(),
                RequestBody.fromBytes(bytes));
    }

    public String toUrl(String key) {
        return "https://" + bucketName + ".s3.amazonaws.com/" + key;
    }

    /** 이 버킷의 S3 주소에서 키를 꺼냅니다. 다른 주소면 null. */
    public String keyOf(String url) {
        if (url == null) {
            return null;
        }
        for (String prefix : new String[]{
                "https://" + bucketName + ".s3.amazonaws.com/",
                "https://" + bucketName + ".s3.ap-northeast-2.amazonaws.com/"}) {
            if (url.startsWith(prefix) && url.length() > prefix.length()) {
                return url.substring(prefix.length());
            }
        }
        return null;
    }

    public String uploadProfileImage(MultipartFile file, Long memberId) {
        try {
            String folder = "profile/" + memberId;
            String fileName = folder + "/" + UUID.randomUUID() + "-" + file.getOriginalFilename();
            Optional<ImageResizer.Resized> resized =
                    ImageResizer.shrinkToWidth(file.getBytes(), ImageResizer.PROFILE_MAX_WIDTH);
            if (resized.isPresent()) {
                putBytes(fileName, resized.get().bytes(), "image/" + resized.get().formatName());
                return toUrl(fileName);
            }
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(fileName)
                    .contentType(file.getContentType())
                    .cacheControl(CACHE_CONTROL)
                    .build();
            s3Client.putObject(request,
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
            return toUrl(fileName);
        } catch (Exception e) {
            throw new CustomException(ErrorCode.FILE_UPLOAD_FAILED);
        }
    }

    public void deleteFolder(String prefix) {
        try {
            ListObjectsV2Request listRequest = ListObjectsV2Request.builder()
                    .bucket(bucketName)
                    .prefix(prefix)
                    .build();
            ListObjectsV2Response listResponse = s3Client.listObjectsV2(listRequest);
            for (S3Object s3Object : listResponse.contents()) {
                s3Client.deleteObject(DeleteObjectRequest.builder()
                        .bucket(bucketName)
                        .key(s3Object.key())
                        .build());
            }
        } catch (Exception e) {
            throw new CustomException(ErrorCode.FILE_DELETE_FAILED);
        }
    }

    public String uploadPdf(File file) {
        try {
            String key = "pdf/" + UUID.randomUUID() + ".pdf";
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentType("application/pdf")
                    .cacheControl(CACHE_CONTROL)
                    .build();
            log.info("S3 업로드 시작");
            s3Client.putObject(request, RequestBody.fromFile(file));
            log.info("S3 업로드 완료");
            return toUrl(key);
        } catch (Exception e) {
            throw new CustomException(ErrorCode.FILE_UPLOAD_FAILED);
        }
    }

    /** 브라우저가 이 키로 직접 PUT 할 수 있는 주소. 크기·Content-Type·Cache-Control이 서명에 들어갑니다. */
    public String presignPut(String key, String contentType, long size) {
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType(contentType)
                .contentLength(size)
                .cacheControl(CACHE_CONTROL)
                .build();
        return s3Presigner.presignPutObject(PutObjectPresignRequest.builder()
                        .signatureDuration(PRESIGN_TTL)
                        .putObjectRequest(put)
                        .build())
                .url()
                .toString();
    }

    public Map<String, String> presignHeaders(String contentType) {
        return Map.of("Content-Type", contentType, "Cache-Control", CACHE_CONTROL);
    }

    /** 객체 크기(바이트). 없으면 FILE_UPLOAD_FAILED. */
    public long objectSize(String key) {
        try {
            return s3Client.headObject(HeadObjectRequest.builder().bucket(bucketName).key(key).build())
                    .contentLength();
        } catch (Exception e) {
            throw new CustomException(ErrorCode.FILE_UPLOAD_FAILED);
        }
    }

    public byte[] downloadBytes(String key) {
        return s3Client.getObjectAsBytes(GetObjectRequest.builder().bucket(bucketName).key(key).build())
                .asByteArray();
    }

    public void downloadToFile(String key, File target) throws java.io.IOException {
        Files.deleteIfExists(target.toPath());
        s3Client.getObject(GetObjectRequest.builder().bucket(bucketName).key(key).build(), target.toPath());
    }

    public void deleteObject(String key) {
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());
    }
}
