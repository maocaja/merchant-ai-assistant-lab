package com.merchant.ai.rag;

public record KnowledgeDocument(
        String id,
        String title,
        String sourcePath,
        String content
) {
}
