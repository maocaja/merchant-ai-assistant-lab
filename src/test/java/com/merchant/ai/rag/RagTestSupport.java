package com.merchant.ai.rag;

import com.merchant.ai.config.RagProperties;

import java.io.IOException;

public final class RagTestSupport {

    private RagTestSupport() {
    }

    public static RagContext createTestContext() throws IOException {
        RagProperties properties = new RagProperties();
        properties.setDocsPath("src/test/resources/docs");
        properties.setTopK(3);

        KnowledgeIngestionService ingestionService = new KnowledgeIngestionService(properties);
        ingestionService.ingest();

        KeywordKnowledgeSearchService searchService = new KeywordKnowledgeSearchService(ingestionService);
        RagAnswerService ragAnswerService = new RagAnswerService(searchService, properties);

        return new RagContext(ingestionService, searchService, ragAnswerService, properties);
    }

    public record RagContext(
            KnowledgeIngestionService ingestionService,
            KeywordKnowledgeSearchService searchService,
            RagAnswerService ragAnswerService,
            RagProperties properties
    ) {
    }
}
