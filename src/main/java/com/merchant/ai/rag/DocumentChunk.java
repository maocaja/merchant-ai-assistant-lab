package com.merchant.ai.rag;

public record DocumentChunk(
        String documentId,
        String documentTitle,
        int chunkIndex,
        String content
) {
}
