package com.mitali.aidoc.service;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.model.StreamingResponseHandler;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * RAG Query Pipeline
 *
 * Step 1: Embed the user's question
 * Step 2: Similarity search in vector store (top-K chunks, filtered by docId + userId)
 * Step 3: Build prompt = system instructions + retrieved context + user question
 * Step 4: Stream GPT-4o response token-by-token via Server-Sent Events (SSE)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagQueryService {

    private final EmbeddingModel embeddingModel;
    private final EmbeddingStore<TextSegment> embeddingStore;
    private final StreamingChatLanguageModel chatModel;

    @Value("${rag.top-k-results:5}")
    private int topK;

    private static final String SYSTEM_PROMPT = """
            You are a helpful AI assistant that answers questions based on the provided document context.
            
            Rules:
            - Answer ONLY based on the provided context chunks below.
            - If the answer is not found in the context, say "I couldn't find that information in the uploaded document."
            - Be concise, accurate, and cite relevant parts of the context when useful.
            - Do NOT make up information that is not present in the context.
            - Format your answer clearly, using bullet points or numbered lists when appropriate.
            
            Context from document:
            {context}
            """;

    /**
     * Answers a question using RAG and streams the response via SSE.
     *
     * @param question user's natural language question
     * @param docId    ID of the document to search within
     * @param userId   ID of the requesting user (security filter)
     * @param emitter  SSE emitter to stream tokens back to the frontend
     */
    public void askStreaming(String question, String docId, Long userId, SseEmitter emitter) {
        log.info("RAG query: docId={}, question='{}'", docId, question);

        try {
            // ── 1. Embed the question ──────────────────────────────────
            Embedding questionEmbedding = embeddingModel.embed(question).content();
            log.debug("Question embedded (dim={})", questionEmbedding.vector().length);

            // ── 2. Similarity search — filter by docId + userId ────────
            Filter filter = MetadataFilterBuilder.metadataKey("docId").isEqualTo(docId)
                    .and(MetadataFilterBuilder.metadataKey("userId").isEqualTo(userId.toString()));

            List<EmbeddingMatch<TextSegment>> matches =
                    embeddingStore.findRelevant(questionEmbedding, topK, 0.5, filter);

            log.info("Found {} relevant chunks (threshold=0.5, topK={})", matches.size(), topK);

            if (matches.isEmpty()) {
                emitter.send(SseEmitter.event()
                        .name("token")
                        .data("I couldn't find relevant information in the document to answer your question."));
                emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                emitter.complete();
                return;
            }

            // ── 3. Build context string from retrieved chunks ──────────
            String context = matches.stream()
                    .map(match -> "- " + match.embedded().text().trim())
                    .collect(Collectors.joining("\n\n"));

            log.debug("Built context from {} chunks:\n{}", matches.size(), context.substring(0, Math.min(300, context.length())));

            // ── 4. Build messages ──────────────────────────────────────
            String systemText = SYSTEM_PROMPT.replace("{context}", context);
            SystemMessage systemMessage = SystemMessage.from(systemText);
            UserMessage userMessage = UserMessage.from(question);

            // ── 5. Stream response via SSE ─────────────────────────────
            chatModel.generate(
                    List.of(systemMessage, userMessage),
                    new StreamingResponseHandler<AiMessage>() {

                        @Override
                        public void onNext(String token) {
                            try {
                                emitter.send(SseEmitter.event().name("token").data(token));
                            } catch (IOException e) {
                                log.warn("Client disconnected during streaming");
                                emitter.completeWithError(e);
                            }
                        }

                        @Override
                        public void onComplete(Response<AiMessage> response) {
                            try {
                                // Send source chunks so frontend can display citations
                                String sources = matches.stream()
                                        .map(m -> m.embedded().metadata().getString("chunkIndex"))
                                        .collect(Collectors.joining(","));
                                emitter.send(SseEmitter.event().name("sources").data(sources));
                                emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                                emitter.complete();
                                log.info("Streaming complete for question: '{}'", question);
                            } catch (IOException e) {
                                emitter.completeWithError(e);
                            }
                        }

                        @Override
                        public void onError(Throwable error) {
                            log.error("LLM streaming error: {}", error.getMessage(), error);
                            emitter.completeWithError(error);
                        }
                    });

        } catch (Exception e) {
            log.error("RAG query failed: {}", e.getMessage(), e);
            emitter.completeWithError(e);
        }
    }
}
