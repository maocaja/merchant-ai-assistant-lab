package com.merchant.ai.rag;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeIngestionServiceTest {

    @Test
    void ingestsMarkdownDocumentsAndChunks() throws Exception {
        RagTestSupport.RagContext context = RagTestSupport.createTestContext();

        assertThat(context.ingestionService().getDocuments()).hasSize(3);
        assertThat(context.ingestionService().getChunks()).isNotEmpty();
        assertThat(context.ingestionService().getDocuments())
                .extracting(KnowledgeDocument::id)
                .contains("devoluciones", "datafono", "abonos");
    }
}
