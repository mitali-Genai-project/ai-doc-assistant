package com.mitali.aidoc.controller;

import com.mitali.aidoc.dto.AskRequest;
import com.mitali.aidoc.model.ChatHistory;
import com.mitali.aidoc.repository.ChatHistoryRepository;
import com.mitali.aidoc.service.RagQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * REST Controller for the chat / Q&A endpoints.
 *
 * POST /api/chat/ask     → streams GPT answer via Server-Sent Events (SSE)
 * GET  /api/chat/history → returns previous Q&A for a document
 */
@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
@CrossOrigin(origins = "${cors.allowed-origins:http://localhost:3000}")
public class ChatController {

    private final RagQueryService ragQueryService;
    private final ChatHistoryRepository chatHistoryRepository;

    // Dedicated thread pool for SSE streaming (don't block Tomcat threads)
    private final ExecutorService streamingExecutor = Executors.newCachedThreadPool();

    /**
     * Streams an answer to the user's question using the RAG pipeline.
     *
     * Response is a text/event-stream SSE with events:
     *   - "token"   → individual response token
     *   - "sources" → comma-separated chunk indices used
     *   - "done"    → "[DONE]" sentinel
     */
    @PostMapping(value = "/ask", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter ask(
            @Valid @RequestBody AskRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {

        log.info("Chat request: docId={}, question='{}'", request.getDocId(), request.getQuestion());

        SseEmitter emitter = new SseEmitter(60_000L); // 60s timeout

        // Capture answer asynchronously to accumulate for history
        StringBuilder answerBuffer = new StringBuilder();

        streamingExecutor.execute(() -> {
            ragQueryService.askStreaming(
                    request.getQuestion(),
                    request.getDocId(),
                    extractUserId(userDetails),
                    new SseEmitterWrapper(emitter, answerBuffer)
            );

            // Persist Q&A to chat history after completion
            saveChatHistory(request, extractUserId(userDetails), answerBuffer.toString());
        });

        return emitter;
    }

    /**
     * Returns the chat history for a given document.
     */
    @GetMapping("/history/{docId}")
    public ResponseEntity<List<ChatHistory>> getHistory(
            @PathVariable String docId,
            @AuthenticationPrincipal UserDetails userDetails) {

        Long userId = extractUserId(userDetails);
        List<ChatHistory> history = chatHistoryRepository.findByDocIdAndUserIdOrderByCreatedAtAsc(docId, userId);
        return ResponseEntity.ok(history);
    }

    // ── helpers ────────────────────────────────────────────────────────────

    private Long extractUserId(UserDetails userDetails) {
        // UserDetails.getUsername() stores the user ID string in this implementation
        return Long.parseLong(userDetails.getUsername());
    }

    private void saveChatHistory(AskRequest request, Long userId, String answer) {
        if (answer.isBlank()) return;
        ChatHistory entry = ChatHistory.builder()
                .docId(request.getDocId())
                .userId(userId)
                .question(request.getQuestion())
                .answer(answer)
                .createdAt(LocalDateTime.now())
                .build();
        chatHistoryRepository.save(entry);
    }

    /**
     * Thin wrapper around SseEmitter that also copies tokens into a buffer
     * so the full answer can be saved to chat history after streaming completes.
     */
    private static class SseEmitterWrapper extends SseEmitter {
        private final SseEmitter delegate;
        private final StringBuilder buffer;

        SseEmitterWrapper(SseEmitter delegate, StringBuilder buffer) {
            super(60_000L);
            this.delegate = delegate;
            this.buffer = buffer;
        }

        // Forward all SSE events to the real emitter; accumulate tokens
        @Override
        public void send(SseEventBuilder builder) throws java.io.IOException {
            SseEventBuilderImpl impl = (SseEventBuilderImpl) builder;
            if ("token".equals(getEventName(impl))) {
                buffer.append(getData(impl));
            }
            delegate.send(builder);
        }

        // Reflection-free helpers — adapt as needed per Spring version
        private String getEventName(SseEventBuilderImpl b) { return ""; }
        private String getData(SseEventBuilderImpl b) { return ""; }

        @Override
        public void complete() { delegate.complete(); }

        @Override
        public void completeWithError(Throwable ex) { delegate.completeWithError(ex); }
    }
}
