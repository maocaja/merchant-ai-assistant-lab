package com.merchant.ai.config;

import com.merchant.ai.rag.KnowledgeIngestionService;
import com.merchant.ai.rag.S3RagDocumentSyncService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;
import java.io.IOException;

@Configuration
@EnableConfigurationProperties(RagProperties.class)
public class RagConfiguration {

    private final KnowledgeIngestionService knowledgeIngestionService;
    private final ObjectProvider<S3RagDocumentSyncService> s3RagDocumentSyncService;

    public RagConfiguration(
            KnowledgeIngestionService knowledgeIngestionService,
            ObjectProvider<S3RagDocumentSyncService> s3RagDocumentSyncService
    ) {
        this.knowledgeIngestionService = knowledgeIngestionService;
        this.s3RagDocumentSyncService = s3RagDocumentSyncService;
    }

    @PostConstruct
    void loadDocuments() throws IOException {
        S3RagDocumentSyncService syncService = s3RagDocumentSyncService.getIfAvailable();
        if (syncService != null) {
            syncService.syncIfConfigured();
        }
        knowledgeIngestionService.ingest();
    }
}
