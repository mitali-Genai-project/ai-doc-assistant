package com.mitali.aidoc.controller;

import com.mitali.aidoc.model.Document;
import com.mitali.aidoc.repository.DocumentRepository;
import com.mitali.aidoc.service.DocumentIngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * REST Controller for document management.
 *
 * POST   /api/documents/upload     → upload and ingest a PDF or DOCX
 * GET    /api/documents            → list all documents for authenticated user
 * DELETE /api/documents/{id}       → delete document and its vectors
 */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
@CrossOrigin(origins = "${cors.allowed-origins:http://localhost:3000}")
public class DocumentController {

    private final DocumentIngestionService ingestionService;
    private final DocumentRepository documentRepository;

    /**
     * Upload a PDF or DOCX file and trigger the RAG ingestion pipeline.
     * Returns immediately with the document metadata (status = PROCESSING).
     * Poll GET /api/documents/{id} to check completion.
     */
    @PostMapping("/upload")
    public ResponseEntity<Document> upload(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserDetails userDetails) throws Exception {

        log.info("Upload request: file={}, size={}", file.getOriginalFilename(), file.getSize());
        Long userId = Long.parseLong(userDetails.getUsername());
        Document document = ingestionService.ingest(file, userId);
        return ResponseEntity.ok(document);
    }

    /**
     * Returns all documents uploaded by the authenticated user.
     */
    @GetMapping
    public ResponseEntity<List<Document>> listDocuments(
            @AuthenticationPrincipal UserDetails userDetails) {

        Long userId = Long.parseLong(userDetails.getUsername());
        List<Document> docs = documentRepository.findByUserIdOrderByUploadedAtDesc(userId);
        return ResponseEntity.ok(docs);
    }

    /**
     * Deletes a document and its associated vector embeddings from the store.
     */
    @DeleteMapping("/{docId}")
    public ResponseEntity<Void> deleteDocument(
            @PathVariable String docId,
            @AuthenticationPrincipal UserDetails userDetails) {

        Long userId = Long.parseLong(userDetails.getUsername());
        Document doc = documentRepository.findByDocIdAndUserId(docId, userId)
                .orElseThrow(() -> new RuntimeException("Document not found: " + docId));

        // TODO: Remove vectors from embedding store (Pinecone supports delete by metadata filter)
        documentRepository.delete(doc);
        log.info("Deleted document: docId={}, userId={}", docId, userId);
        return ResponseEntity.noContent().build();
    }
}
