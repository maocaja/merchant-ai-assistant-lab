package com.merchant.ai.rag;

import java.util.List;

/**
 * Contrato para generar embeddings de texto.
 * Futura implementación con Spring AI + pgvector.
 */
public interface EmbeddingService {

    float[] embed(String text);

    List<float[]> embedAll(List<String> texts);
}
