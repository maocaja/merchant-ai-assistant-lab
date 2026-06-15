package com.merchant.ai.rag;

import java.util.List;

public record RagAnswer(
        String answer,
        List<String> sourceDocuments
) {
}
