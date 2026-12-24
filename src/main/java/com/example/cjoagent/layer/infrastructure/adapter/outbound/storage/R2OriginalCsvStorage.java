package com.example.cjoagent.layer.infrastructure.adapter.outbound.storage;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.port.outbound.OriginalCsvStoragePort;

import jakarta.annotation.PreDestroy;

import lombok.extern.slf4j.Slf4j;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Component
@Slf4j
@ConditionalOnProperty(name = "cjo.profiles.storage", havingValue = "r2")
public class R2OriginalCsvStorage implements OriginalCsvStoragePort {
    private final S3Client client;
    private final String bucket;

    /** Kiểm tra cấu hình R2 và tạo S3 client theo chế độ tương thích của kho CSV. */
    public R2OriginalCsvStorage(
            @Value("${cjo.profiles.r2.endpoint}") String endpoint,
            @Value("${cjo.profiles.r2.bucket}") String bucket,
            @Value("${cjo.profiles.r2.access-key}") String key,
            @Value("${cjo.profiles.r2.secret-key}") String secret) {
        if (endpoint.isBlank() || bucket.isBlank() || key.isBlank() || secret.isBlank()) {
            throw new IllegalArgumentException("Thiếu cấu hình kho CSV R2.");
        }
        if (key.length() != 32) {
            throw new IllegalArgumentException(
                    "CJO R2 access-key cần là Access Key ID gồm 32 ký tự từ thông tin S3 của R2. "
                            + "Kiểm tra cjo.profiles.r2.access-key trong cấu hình đang dùng.");
        }
        var endpointUri = URI.create(endpoint);
        if (endpointUri.getHost() == null
                || !"https".equals(endpointUri.getScheme())
                || !(endpointUri.getPath().isEmpty() || endpointUri.getPath().equals("/"))
                || endpointUri.getQuery() != null
                || endpointUri.getFragment() != null) {
            throw new IllegalArgumentException(
                    "Endpoint R2 cần là https://<ACCOUNT_ID>.r2.cloudflarestorage.com, tên bucket"
                            + " đặt riêng.");
        }
        this.bucket = bucket;
        this.client =
                S3Client.builder()
                        .endpointOverride(endpointUri)
                        .region(Region.of("auto"))
                        .forcePathStyle(true)
                        .serviceConfiguration(
                                S3Configuration.builder().chunkedEncodingEnabled(false).build())
                        .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                        .credentialsProvider(
                                StaticCredentialsProvider.create(
                                        AwsBasicCredentials.create(key, secret)))
                        .overrideConfiguration(
                                config ->
                                        config.apiCallTimeout(Duration.ofSeconds(20))
                                                .apiCallAttemptTimeout(Duration.ofSeconds(8)))
                        .build();
    }

    /** Tạo object theo ID đợt với điều kiện If-None-Match. Nếu object đã tồn tại, trả false. */
    @Override
    public boolean create(UUID importId, InputStream content, long contentLength)
            throws IOException {
        try {
            client.putObject(
                    request ->
                            request.bucket(bucket)
                                    .key(OriginalCsvStoragePort.objectKey(importId))
                                    .ifNoneMatch("*")
                                    .contentType("text/csv"),
                    RequestBody.fromInputStream(content, contentLength));
            return true;
        } catch (S3Exception ex) {
            if (ex.statusCode() == 412) {
                return false;
            }
            log.warn(
                    "R2 CSV upload failed importId={} status={} code={} requestId={} detail={}",
                    importId,
                    ex.statusCode(),
                    ex.awsErrorDetails() == null ? null : ex.awsErrorDetails().errorCode(),
                    ex.requestId(),
                    ex.awsErrorDetails() == null ? null : ex.awsErrorDetails().errorMessage());
            throw new IOException("Không lưu được CSV lên R2.", ex);
        } catch (SdkException ex) {
            throw new IOException("Không lưu được CSV lên R2.", ex);
        }
    }

    /** Mở CSV gốc theo ID đợt. Phân biệt object không còn với lỗi đọc tạm thời để worker xử lý phù hợp. */
    @Override
    public InputStream open(UUID importId) throws IOException {
        try {
            return client.getObject(
                    request ->
                            request.bucket(bucket).key(OriginalCsvStoragePort.objectKey(importId)));
        } catch (S3Exception ex) {
            String code = ex.awsErrorDetails() == null ? "" : ex.awsErrorDetails().errorCode();
            if ("NoSuchKey".equals(code) || "NotFound".equals(code)) {
                throw new FileNotFoundException(importId.toString());
            }
            throw new IOException("Không đọc được CSV từ R2.", ex);
        } catch (SdkException ex) {
            throw new IOException("Không đọc được CSV từ R2.", ex);
        }
    }

    /** Đóng S3 client khi Spring dừng ứng dụng. */
    @PreDestroy
    public void close() {
        client.close();
    }
}
