package com.merchant.ai.rag;

import java.util.List;

/**
 * Contrato de búsqueda sobre la base de conocimiento.
 * Implementación actual: keywords. Futura: {@code VectorKnowledgeSearchService} con pgvector.
 */
public interface KnowledgeSearchService {

    List<DocumentChunk> search(String query, int topK);
}
