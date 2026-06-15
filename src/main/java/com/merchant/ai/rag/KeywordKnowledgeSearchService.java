package com.merchant.ai.rag;

import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class KeywordKnowledgeSearchService implements KnowledgeSearchService {

    private final KnowledgeIngestionService ingestionService;

    public KeywordKnowledgeSearchService(KnowledgeIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @Override
    public List<DocumentChunk> search(String query, int topK) {
        Set<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) {
            return List.of();
        }

        return ingestionService.getChunks().stream()
                .map(chunk -> new ScoredChunk(chunk, score(chunk.content(), queryTokens)))
                .filter(scored -> scored.score() > 0)
                .sorted(Comparator.comparingInt(ScoredChunk::score).reversed())
                .limit(topK)
                .map(ScoredChunk::chunk)
                .toList();
    }

    private int score(String content, Set<String> queryTokens) {
        Set<String> contentTokens = tokenize(content);
        int matches = 0;
        for (String token : queryTokens) {
            if (contentTokens.contains(token)) {
                matches++;
            }
        }
        return matches;
    }

    static Set<String> tokenize(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(token -> token.length() > 2)
                .collect(Collectors.toSet());
    }

    private record ScoredChunk(DocumentChunk chunk, int score) {
    }
}
