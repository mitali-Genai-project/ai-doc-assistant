package com.mitali.aidoc.service;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RagQueryService Unit Tests")
class RagQueryServiceTest {

    @Mock private EmbeddingModel embeddingModel;
    @Mock private EmbeddingStore<TextSegment> embeddingStore;
    @Mock private StreamingChatLanguageModel chatModel;
    @Mock private SseEmitter emitter;

    @InjectMocks
    private RagQueryService ragQueryService;

    private static final String DOC_ID = "test-doc-123";
    private static final Long USER_ID = 1L;
    private static final String QUESTION = "What is this document about?";

    @BeforeEach
    void setUp() {
        // Inject @Value fields via reflection
        org.springframework.test.util.ReflectionTestUtils.setField(ragQueryService, "topK", 5);
    }

    @Test
    @DisplayName("Should complete SSE emitter with fallback when no matching chunks found")
    void whenNoChunksFound_shouldSendNoInfoMessage() throws Exception {
        // Given
        float[] dummyVector = new float[1536];
        when(embeddingModel.embed(anyString()))
                .thenReturn(Response.from(Embedding.from(dummyVector)));
        when(embeddingStore.findRelevant(any(), anyInt(), anyDouble(), any()))
                .thenReturn(List.of());

        // When
        ragQueryService.askStreaming(QUESTION, DOC_ID, USER_ID, emitter);

        // Then
        verify(emitter, times(1)).send(argThat(event -> event.toString().contains("token")));
        verify(emitter, times(1)).complete();
        verify(chatModel, never()).generate(any(), any());
    }

    @Test
    @DisplayName("Should call LLM when relevant chunks are found")
    void whenChunksFound_shouldInvokeChatModel() {
        // Given
        float[] dummyVector = new float[1536];
        TextSegment segment = TextSegment.from("This document is about machine learning.");
        EmbeddingMatch<TextSegment> match = new EmbeddingMatch<>(0.9, "id1",
                Embedding.from(dummyVector), segment);

        when(embeddingModel.embed(anyString()))
                .thenReturn(Response.from(Embedding.from(dummyVector)));
        when(embeddingStore.findRelevant(any(), anyInt(), anyDouble(), any()))
                .thenReturn(List.of(match));

        // When
        ragQueryService.askStreaming(QUESTION, DOC_ID, USER_ID, emitter);

        // Then
        verify(chatModel, times(1)).generate(anyList(), any());
    }

    @Test
    @DisplayName("Should complete SSE emitter with error on embedding failure")
    void whenEmbeddingFails_shouldCompleteWithError() {
        // Given
        when(embeddingModel.embed(anyString()))
                .thenThrow(new RuntimeException("OpenAI API error"));

        // When
        ragQueryService.askStreaming(QUESTION, DOC_ID, USER_ID, emitter);

        // Then
        verify(emitter, times(1)).completeWithError(any(RuntimeException.class));
    }
}
