package com.merchant.ai.rag;

import com.merchant.ai.config.MerchantInternalProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RagReloadControllerTest {

    private MerchantInternalProperties internalProperties;
    private RagReloadService ragReloadService;

    @BeforeEach
    void setUp() {
        internalProperties = new MerchantInternalProperties();
        internalProperties.setToken("test-internal-token");
        ragReloadService = new RagReloadService(
                new ObjectProvider<>() {
                    @Override
                    public S3RagDocumentSyncService getObject() {
                        return null;
                    }

                    @Override
                    public S3RagDocumentSyncService getObject(Object... args) {
                        return null;
                    }

                    @Override
                    public S3RagDocumentSyncService getIfAvailable() {
                        return null;
                    }

                    @Override
                    public S3RagDocumentSyncService getIfUnique() {
                        return null;
                    }
                },
                new KnowledgeIngestionService(new com.merchant.ai.config.RagProperties())
        );
    }

    @Test
    void returnsUnauthorizedWithoutToken() {
        RagReloadController controller = new RagReloadController(ragReloadService, internalProperties);

        assertThatThrownBy(() -> controller.reload(null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401");
    }

    @Test
    void returnsUnauthorizedWithWrongToken() {
        RagReloadController controller = new RagReloadController(ragReloadService, internalProperties);

        assertThatThrownBy(() -> controller.reload("wrong"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401");
    }

    @Test
    void reloadsRagWithValidToken() throws IOException {
        RagReloadController controller = new RagReloadController(ragReloadService, internalProperties);

        RagReloadResponse response = controller.reload("test-internal-token");

        assertThat(response.documentsLoaded()).isGreaterThanOrEqualTo(0);
        assertThat(response.chunksLoaded()).isGreaterThanOrEqualTo(0);
        assertThat(response.filesDownloaded()).isEqualTo(0);
    }
}
