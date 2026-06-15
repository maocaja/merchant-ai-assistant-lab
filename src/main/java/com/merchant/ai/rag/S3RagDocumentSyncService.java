package com.merchant.ai.rag;

import com.merchant.ai.config.RagProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Service
public class S3RagDocumentSyncService {

    private static final Logger log = LoggerFactory.getLogger(S3RagDocumentSyncService.class);

    private final RagProperties ragProperties;

    public S3RagDocumentSyncService(RagProperties ragProperties) {
        this.ragProperties = ragProperties;
    }

    public List<String> syncIfConfigured() throws IOException {
        if (!StringUtils.hasText(ragProperties.getS3Bucket())) {
            return List.of();
        }

        String bucket = ragProperties.getS3Bucket();
        String prefix = normalizePrefix(ragProperties.getS3Prefix());
        Path targetDir = Path.of(ragProperties.getDocsPath());
        Files.createDirectories(targetDir);

        String region = System.getenv().getOrDefault("AWS_REGION", "us-east-1");
        List<String> downloaded = new ArrayList<>();

        try (S3Client s3 = S3Client.builder().region(Region.of(region)).build()) {
            ListObjectsV2Request request = ListObjectsV2Request.builder()
                    .bucket(bucket)
                    .prefix(prefix)
                    .build();

            s3.listObjectsV2Paginator(request).stream()
                    .flatMap(page -> page.contents().stream())
                    .map(S3Object::key)
                    .filter(key -> key.endsWith(".md"))
                    .forEach(key -> downloadObject(s3, bucket, key, prefix, targetDir, downloaded));
        }

        log.info("S3 RAG sync completed: bucket={} prefix={} files={}", bucket, prefix, downloaded.size());
        return List.copyOf(downloaded);
    }

    private void downloadObject(S3Client s3, String bucket, String key, String prefix,
                                Path targetDir, List<String> downloaded) {
        String relativeName = key.startsWith(prefix) ? key.substring(prefix.length()) : key;
        Path targetFile = targetDir.resolve(relativeName);
        try {
            Files.createDirectories(targetFile.getParent());
            if (Files.exists(targetFile)) {
                Files.delete(targetFile);
            }
            s3.getObject(req -> req.bucket(bucket).key(key), ResponseTransformer.toFile(targetFile));
            downloaded.add(relativeName);
            log.info("Downloaded RAG document from S3: s3://{}/{} -> {}", bucket, key, targetFile);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to download S3 object: s3://" + bucket + "/" + key, ex);
        }
    }

    static String normalizePrefix(String prefix) {
        if (!StringUtils.hasText(prefix)) {
            return "";
        }
        return prefix.endsWith("/") ? prefix : prefix + "/";
    }
}
