package com.merchant.ai.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;

@Service
public class RagReloadService {

    private static final Logger log = LoggerFactory.getLogger(RagReloadService.class);

    private final ObjectProvider<S3RagDocumentSyncService> s3RagDocumentSyncService;
    private final KnowledgeIngestionService knowledgeIngestionService;

    public RagReloadService(
            ObjectProvider<S3RagDocumentSyncService> s3RagDocumentSyncService,
            KnowledgeIngestionService knowledgeIngestionService
    ) {
        this.s3RagDocumentSyncService = s3RagDocumentSyncService;
        this.knowledgeIngestionService = knowledgeIngestionService;
    }

    public RagReloadResponse reload() throws IOException {
        List<String> downloaded = List.of();
        S3RagDocumentSyncService syncService = s3RagDocumentSyncService.getIfAvailable();
        if (syncService != null) {
            downloaded = syncService.syncIfConfigured();
        }

        knowledgeIngestionService.ingest();

        RagReloadResponse response = new RagReloadResponse(
                downloaded.size(),
                knowledgeIngestionService.getDocuments().size(),
                knowledgeIngestionService.getChunks().size()
        );

        log.info(
                "RAG reload completed filesDownloaded={} documentsLoaded={} chunksLoaded={}",
                response.filesDownloaded(),
                response.documentsLoaded(),
                response.chunksLoaded()
        );

        return response;
    }
}
