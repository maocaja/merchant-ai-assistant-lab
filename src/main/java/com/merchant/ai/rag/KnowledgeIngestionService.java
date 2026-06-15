package com.merchant.ai.rag;

import com.merchant.ai.config.RagProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

@Service
public class KnowledgeIngestionService {

    private final RagProperties ragProperties;
    private List<KnowledgeDocument> documents = List.of();
    private List<DocumentChunk> chunks = List.of();

    public KnowledgeIngestionService(RagProperties ragProperties) {
        this.ragProperties = ragProperties;
    }

    public void ingest() throws IOException {
        Path docsDirectory = Path.of(ragProperties.getDocsPath());
        if (!Files.isDirectory(docsDirectory)) {
            documents = List.of();
            chunks = List.of();
            return;
        }

        List<KnowledgeDocument> loadedDocuments = new ArrayList<>();
        List<DocumentChunk> loadedChunks = new ArrayList<>();

        try (Stream<Path> paths = Files.list(docsDirectory)) {
            paths.filter(path -> path.toString().endsWith(".md"))
                    .sorted()
                    .forEach(path -> loadDocument(path, loadedDocuments, loadedChunks));
        }

        documents = List.copyOf(loadedDocuments);
        chunks = List.copyOf(loadedChunks);
    }

    public List<KnowledgeDocument> getDocuments() {
        return documents;
    }

    public List<DocumentChunk> getChunks() {
        return chunks;
    }

    private void loadDocument(Path path, List<KnowledgeDocument> loadedDocuments, List<DocumentChunk> loadedChunks) {
        try {
            String content = Files.readString(path);
            String fileName = path.getFileName().toString();
            String id = fileName.replace(".md", "");
            String title = extractTitle(content, id);

            KnowledgeDocument document = new KnowledgeDocument(id, title, path.toString(), content);
            loadedDocuments.add(document);
            loadedChunks.addAll(chunkDocument(document));
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load document: " + path, ex);
        }
    }

    static String extractTitle(String content, String fallback) {
        return content.lines()
                .filter(line -> line.startsWith("# "))
                .map(line -> line.substring(2).trim())
                .findFirst()
                .orElse(fallback);
    }

    static List<DocumentChunk> chunkDocument(KnowledgeDocument document) {
        String[] paragraphs = document.content().split("\\n\\n+");
        List<DocumentChunk> documentChunks = new ArrayList<>();

        for (int i = 0; i < paragraphs.length; i++) {
            String paragraph = paragraphs[i].trim();
            if (!paragraph.isBlank()) {
                documentChunks.add(new DocumentChunk(
                        document.id(),
                        document.title(),
                        i,
                        paragraph
                ));
            }
        }

        return documentChunks;
    }
}
