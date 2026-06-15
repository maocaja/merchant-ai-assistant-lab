package com.merchant.ai.rag;

public record RagReloadResponse(
        int filesDownloaded,
        int documentsLoaded,
        int chunksLoaded
) {
}
