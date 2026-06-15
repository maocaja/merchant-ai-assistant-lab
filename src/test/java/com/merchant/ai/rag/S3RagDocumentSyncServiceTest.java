package com.merchant.ai.rag;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class S3RagDocumentSyncServiceTest {

    @Test
    void normalizesPrefixWithTrailingSlash() {
        assertThat(S3RagDocumentSyncService.normalizePrefix("docs")).isEqualTo("docs/");
        assertThat(S3RagDocumentSyncService.normalizePrefix("docs/")).isEqualTo("docs/");
        assertThat(S3RagDocumentSyncService.normalizePrefix("")).isEqualTo("");
    }
}
