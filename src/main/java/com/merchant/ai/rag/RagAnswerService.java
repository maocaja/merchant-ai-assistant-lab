package com.merchant.ai.rag;

import com.merchant.ai.config.RagProperties;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class RagAnswerService {

    private static final String NOT_FOUND_MESSAGE = "No encontré información suficiente";

    private final KnowledgeSearchService knowledgeSearchService;
    private final RagProperties ragProperties;

    public RagAnswerService(KnowledgeSearchService knowledgeSearchService, RagProperties ragProperties) {
        this.knowledgeSearchService = knowledgeSearchService;
        this.ragProperties = ragProperties;
    }

    public RagAnswer answer(String question) {
        List<DocumentChunk> chunks = knowledgeSearchService.search(question, ragProperties.getTopK());

        if (chunks.isEmpty()) {
            return new RagAnswer(NOT_FOUND_MESSAGE, List.of());
        }

        String answer = chunks.stream()
                .map(DocumentChunk::content)
                .distinct()
                .collect(Collectors.joining("\n\n"));

        List<String> sourceDocuments = chunks.stream()
                .map(DocumentChunk::documentTitle)
                .distinct()
                .toList();

        return new RagAnswer(answer, sourceDocuments);
    }
}
