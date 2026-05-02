package com.mitali.aidoc.service;

import com.mitali.aidoc.model.Document;
import com.mitali.aidoc.model.DocumentStatus;
import com.mitali.aidoc.repository.DocumentRepository;
import dev.langchain4j.data.document.DocumentParser;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.parser.apache.pdfbox.ApachePdfBoxDocumentParser;
import dev.langchain4j.data.document.parser.apache.poi.ApachePoiDocumentParser;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * RAG Ingestion Pipeline
 *
 * Step 1: Parse uploaded file (PDF or DOCX) → raw text
 * Step 2: Split text into overlapping chunks
 * Step 3: Embed each chunk via OpenAI text-embedding-ada-002
 * Step 4: Upsert embeddings + metadata into vector store (Pinecone / pgvector)
 * Step 5: Persist document metadata to PostgreSQL
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentIngestionService {

    private final EmbeddingModel embeddingModel;
    private final EmbeddingStore<TextSegment> embeddingStore;
    private final DocumentRepository documentRepository;

    @Value("${rag.chunk-size:512}")
    private int chunkSize;

    @Value("${rag.chunk-overlap:50}")
    private int chunkOverlap;

    /**
     * Ingest a document: parse → chunk → embed → store in vector DB.
     *
     * @param file       uploaded multipart file (PDF or DOCX)
     * @param userId     owning user's ID
     * @return persisted Document entity with COMPLETED status
     */
    public Document ingest(MultipartFile file, Long userId) throws Exception {
        String docId = UUID.randomUUID().toString();
        String fileName = file.getOriginalFilename();
        log.info("Starting ingestion for document: {} (docId={})", fileName, docId);

        // ── 1. Persist initial record ──────────────────────────────────
        Document document = Document.builder()
                .docId(docId)
                .fileName(fileName)
                .fileSize(file.getSize())
                .contentType(file.getContentType())
                .userId(userId)
                .status(DocumentStatus.PROCESSING)
                .uploadedAt(LocalDateTime.now())
                .build();
        documentRepository.save(document);

        try {
            // ── 2. Parse file to text ──────────────────────────────────
            dev.langchain4j.data.document.Document langchainDoc = parseFile(file);
            log.debug("Parsed document text length: {} chars", langchainDoc.text().length());

            // ── 3. Split into overlapping chunks ──────────────────────
            DocumentSplitter splitter = DocumentSplitters.recursive(chunkSize, chunkOverlap);
            List<TextSegment> segments = splitter.split(langchainDoc);
            log.info("Split into {} chunks (size={}, overlap={})", segments.size(), chunkSize, chunkOverlap);

            // ── 4. Attach document metadata to each segment ───────────
            List<TextSegment> segmentsWithMeta = new ArrayList<>();
            for (int i = 0; i < segments.size(); i++) {
                TextSegment seg = segments.get(i);
                Metadata meta = seg.metadata()
                        .put("docId", docId)
                        .put("userId", userId.toString())
                        .put("fileName", fileName)
                        .put("chunkIndex", String.valueOf(i))
                        .put("totalChunks", String.valueOf(segments.size()));
                segmentsWithMeta.add(TextSegment.from(seg.text(), meta));
            }

            // ── 5. Embed all chunks (batch call to OpenAI) ─────────────
            List<Embedding> embeddings = embeddingModel.embedAll(segmentsWithMeta).content();
            log.info("Generated {} embeddings (dim={})", embeddings.size(),
                    embeddings.isEmpty() ? 0 : embeddings.get(0).vector().length);

            // ── 6. Upsert to vector store ──────────────────────────────
            embeddingStore.addAll(embeddings, segmentsWithMeta);
            log.info("Upserted {} vectors to embedding store", embeddings.size());

            // ── 7. Update document as COMPLETED ───────────────────────
            document.setStatus(DocumentStatus.COMPLETED);
            document.setChunkCount(segments.size());
            document.setProcessedAt(LocalDateTime.now());
            documentRepository.save(document);

            log.info("Ingestion complete for docId={}", docId);
            return document;

        } catch (Exception e) {
            log.error("Ingestion failed for docId={}: {}", docId, e.getMessage(), e);
            document.setStatus(DocumentStatus.FAILED);
            document.setErrorMessage(e.getMessage());
            documentRepository.save(document);
            throw e;
        }
    }

    /**
     * Select the right LangChain4j document parser based on file MIME type.
     */
    private dev.langchain4j.data.document.Document parseFile(MultipartFile file) throws Exception {
        String contentType = file.getContentType() != null ? file.getContentType() : "";
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";

        DocumentParser parser;
        if (contentType.contains("pdf") || fileName.endsWith(".pdf")) {
            parser = new ApachePdfBoxDocumentParser();
        } else if (contentType.contains("word") || fileName.endsWith(".docx") || fileName.endsWith(".doc")) {
            parser = new ApachePoiDocumentParser();
        } else {
            throw new IllegalArgumentException("Unsupported file type: " + contentType +
                    ". Only PDF and DOCX files are supported.");
        }

        try (InputStream inputStream = file.getInputStream()) {
            return parser.parse(inputStream);
        }
    }
}
