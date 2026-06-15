package com.merchant.ai.rag;

import java.util.List;

/**
 * Implementación futura con PostgreSQL + pgvector y {@link EmbeddingService}.
 * Reemplazará a {@link KeywordKnowledgeSearchService} cuando los embeddings estén disponibles.
 */
public class VectorKnowledgeSearchService implements KnowledgeSearchService {

    private final EmbeddingService embeddingService;

    public VectorKnowledgeSearchService(EmbeddingService embeddingService) {
        this.embeddingService = embeddingService;
    }

    @Override
    public List<DocumentChunk> search(String query, int topK) {
        throw new UnsupportedOperationException(
                "Vector search is not enabled yet. Use KeywordKnowledgeSearchService."
        );
    }
}
