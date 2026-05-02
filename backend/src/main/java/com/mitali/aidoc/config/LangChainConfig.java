package com.mitali.aidoc.config;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiEmbeddingModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;
import dev.langchain4j.store.embedding.pinecone.PineconeEmbeddingStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Core LangChain4j configuration.
 *
 * Registers:
 *  - OpenAI Streaming Chat Model (GPT-4o)
 *  - OpenAI Embedding Model (text-embedding-ada-002)
 *  - Vector Store: Pinecone (prod) or pgvector (dev), selected via rag.vector-store property
 */
@Slf4j
@Configuration
public class LangChainConfig {

    // OpenAI
    @Value("${langchain4j.openai.api-key}")
    private String openAiApiKey;

    @Value("${langchain4j.openai.chat-model.model-name}")
    private String chatModelName;

    @Value("${langchain4j.openai.chat-model.temperature}")
    private double temperature;

    @Value("${langchain4j.openai.embedding-model.model-name}")
    private String embeddingModelName;

    // Pinecone
    @Value("${pinecone.api-key:}")
    private String pineconeApiKey;

    @Value("${pinecone.environment:us-east-1-aws}")
    private String pineconeEnvironment;

    @Value("${pinecone.index-name:ai-doc-assistant}")
    private String pineconeIndexName;

    @Value("${pinecone.namespace:documents}")
    private String pineconeNamespace;

    // pgvector
    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Value("${spring.datasource.username}")
    private String datasourceUsername;

    @Value("${spring.datasource.password}")
    private String datasourcePassword;

    // RAG
    @Value("${rag.vector-store:pgvector}")
    private String vectorStoreType;

    // ── Chat Model ────────────────────────────────────────────────────────

    /**
     * Streaming chat model — responses stream token-by-token to the frontend via SSE.
     */
    @Bean
    public StreamingChatLanguageModel streamingChatLanguageModel() {
        log.info("Initialising OpenAI Streaming Chat Model: {}", chatModelName);
        return OpenAiStreamingChatModel.builder()
                .apiKey(openAiApiKey)
                .modelName(chatModelName)
                .temperature(temperature)
                .build();
    }

    // ── Embedding Model ───────────────────────────────────────────────────

    /**
     * OpenAI text-embedding-ada-002 — produces 1536-dimension dense vectors.
     */
    @Bean
    public EmbeddingModel embeddingModel() {
        log.info("Initialising OpenAI Embedding Model: {}", embeddingModelName);
        return OpenAiEmbeddingModel.builder()
                .apiKey(openAiApiKey)
                .modelName(embeddingModelName)
                .build();
    }

    // ── Vector Store ──────────────────────────────────────────────────────

    /**
     * Selects the vector store implementation based on the rag.vector-store config property.
     *
     * "pinecone" → managed cloud vector DB (production)
     * "pgvector" → PostgreSQL pgvector extension (local development — no extra infra)
     */
    @Bean
    public EmbeddingStore<TextSegment> embeddingStore() {
        if ("pinecone".equalsIgnoreCase(vectorStoreType)) {
            log.info("Using Pinecone vector store (index: {})", pineconeIndexName);
            return PineconeEmbeddingStore.builder()
                    .apiKey(pineconeApiKey)
                    .environment(pineconeEnvironment)
                    .projectName(pineconeIndexName)
                    .index(pineconeIndexName)
                    .nameSpace(pineconeNamespace)
                    .build();
        }

        // Default: pgvector (local dev)
        log.info("Using pgvector embedding store (local dev mode)");
        // Parse JDBC URL for pgvector builder
        // jdbc:postgresql://localhost:5432/aidoc → host=localhost, port=5432, db=aidoc
        String url = datasourceUrl.replace("jdbc:postgresql://", "");
        String[] hostAndRest = url.split("/");
        String[] hostPort = hostAndRest[0].split(":");
        String host = hostPort[0];
        int port = hostPort.length > 1 ? Integer.parseInt(hostPort[1]) : 5432;
        String database = hostAndRest[1].split("\\?")[0];

        return PgVectorEmbeddingStore.builder()
                .host(host)
                .port(port)
                .database(database)
                .user(datasourceUsername)
                .password(datasourcePassword)
                .table("document_embeddings")
                .dimension(1536)           // text-embedding-ada-002 output dimension
                .createTable(true)
                .build();
    }
}
