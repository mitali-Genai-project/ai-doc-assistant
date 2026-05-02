# 🤖 AI Document Q&A Assistant

A production-grade **Retrieval-Augmented Generation (RAG)** application that lets users upload documents (PDF/Word) and ask natural language questions — powered by **LangChain4j**, **OpenAI GPT-4**, and **Pinecone Vector Database**.

![Java](https://img.shields.io/badge/Java-17-orange?style=flat-square&logo=java)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2-brightgreen?style=flat-square&logo=springboot)
![React](https://img.shields.io/badge/React-18-blue?style=flat-square&logo=react)
![LangChain4j](https://img.shields.io/badge/LangChain4j-0.31-yellow?style=flat-square)
![Pinecone](https://img.shields.io/badge/Pinecone-VectorDB-purple?style=flat-square)
![Docker](https://img.shields.io/badge/Docker-Ready-blue?style=flat-square&logo=docker)
![AWS](https://img.shields.io/badge/AWS-EC2-orange?style=flat-square&logo=amazonaws)

---

## 📌 Overview

This project demonstrates a full **GenAI pipeline** from document ingestion to LLM-powered Q&A:

```
User Upload → Text Extraction → Chunking → Embedding → Vector Store
                                                              ↓
User Question → Embed Question → Similarity Search → Top-K Chunks → LLM → Answer
```

### Key Features
- 📄 **Multi-format upload** — PDF and DOCX support
- 🔍 **Semantic search** — Vector similarity via Pinecone / pgvector
- 🧠 **RAG pipeline** — Context-aware answers using GPT-4o
- 💬 **Streaming responses** — Real-time answer streaming via SSE
- 📚 **Multi-document** — Upload and query multiple documents
- 🔒 **JWT Auth** — Secure document management per user
- 🐳 **Docker Compose** — One-command local setup

---

## 🏗️ Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                        React Frontend                        │
│          Upload UI  ·  Chat Interface  ·  Doc Manager        │
└──────────────────────────┬──────────────────────────────────┘
                           │ REST / SSE
┌──────────────────────────▼──────────────────────────────────┐
│                   Spring Boot Backend                        │
│                                                              │
│   ┌─────────────┐   ┌──────────────┐   ┌────────────────┐  │
│   │  Document   │   │   RAG Query  │   │  Auth Service  │  │
│   │  Ingestion  │   │   Service    │   │  (JWT + BCrypt)│  │
│   │  Service    │   │              │   │                │  │
│   └──────┬──────┘   └──────┬───────┘   └────────────────┘  │
│          │                 │                                  │
│   ┌──────▼──────┐   ┌──────▼───────┐                        │
│   │ LangChain4j │   │  LangChain4j │                        │
│   │ Embedding   │   │  Chat Model  │                        │
│   │ Model       │   │  (GPT-4o)    │                        │
│   └──────┬──────┘   └──────┬───────┘                        │
└──────────┼─────────────────┼──────────────────────────────--┘
           │                 │
    ┌──────▼──────┐   ┌──────▼───────┐   ┌─────────────────┐
    │  Pinecone   │   │  PostgreSQL  │   │     Redis       │
    │  Vector DB  │   │  + pgvector  │   │   (Session      │
    │  (Cloud)    │   │  (local dev) │   │    Cache)       │
    └─────────────┘   └──────────────┘   └─────────────────┘
```

---

## 🛠️ Tech Stack

| Layer | Technology |
|-------|-----------|
| Backend | Java 17, Spring Boot 3.2, Spring Security |
| GenAI | LangChain4j 0.31, OpenAI GPT-4o, text-embedding-ada-002 |
| Vector DB | Pinecone (prod), pgvector/PostgreSQL (dev) |
| Frontend | React 18, Vite, TailwindCSS, React Query |
| Messaging | Apache Kafka (async ingestion) |
| Cache | Redis |
| Database | PostgreSQL 15 |
| DevOps | Docker, Docker Compose, GitHub Actions CI |
| Cloud | AWS EC2, AWS S3 (document storage) |
| Testing | JUnit 5, Mockito, TestContainers |

---

## 🚀 Quick Start

### Prerequisites
- Java 17+
- Node.js 18+
- Docker & Docker Compose
- OpenAI API Key ([get one here](https://platform.openai.com/api-keys))
- Pinecone API Key ([free tier](https://www.pinecone.io/)) — or use pgvector locally

### 1. Clone the repository
```bash
git clone https://github.com/YOUR_USERNAME/ai-doc-assistant.git
cd ai-doc-assistant
```

### 2. Configure environment
```bash
cp backend/.env.example backend/.env
# Edit backend/.env and add your API keys
```

```env
OPENAI_API_KEY=sk-...
PINECONE_API_KEY=your-pinecone-key
PINECONE_ENVIRONMENT=us-east-1-aws
PINECONE_INDEX_NAME=ai-doc-assistant
JWT_SECRET=your-secret-key-min-32-chars
```

### 3. Start with Docker Compose (recommended)
```bash
docker-compose up -d
```
App will be available at: **http://localhost:3000**

### 4. Or run locally
```bash
# Terminal 1 – Backend
cd backend
./mvnw spring-boot:run

# Terminal 2 – Frontend
cd frontend
npm install
npm run dev
```

---

## 📁 Project Structure

```
ai-doc-assistant/
├── backend/
│   ├── src/main/java/com/mitali/aidoc/
│   │   ├── controller/          # REST Controllers
│   │   │   ├── AuthController.java
│   │   │   ├── DocumentController.java
│   │   │   └── ChatController.java
│   │   ├── service/             # Business Logic
│   │   │   ├── DocumentIngestionService.java   ← RAG ingestion pipeline
│   │   │   ├── RagQueryService.java             ← RAG query pipeline
│   │   │   ├── EmbeddingService.java
│   │   │   └── AuthService.java
│   │   ├── config/              # Spring configs
│   │   │   ├── LangChainConfig.java             ← LLM + VectorStore beans
│   │   │   ├── SecurityConfig.java
│   │   │   └── KafkaConfig.java
│   │   ├── model/               # JPA Entities
│   │   │   ├── Document.java
│   │   │   ├── ChatHistory.java
│   │   │   └── User.java
│   │   └── repository/          # Spring Data JPA
│   ├── src/test/                # JUnit + Mockito tests
│   ├── Dockerfile
│   └── pom.xml
├── frontend/
│   ├── src/
│   │   ├── components/          # Reusable UI components
│   │   ├── pages/               # Route pages
│   │   │   ├── UploadPage.jsx
│   │   │   └── ChatPage.jsx
│   │   ├── services/            # API layer (Axios)
│   │   └── hooks/               # Custom React hooks
│   ├── Dockerfile
│   └── package.json
├── docker-compose.yml
├── .github/workflows/ci.yml     # GitHub Actions CI
└── README.md
```

---

## 🔬 RAG Pipeline Deep Dive

### Ingestion Pipeline
```
PDF/DOCX Upload
      ↓
Text Extraction (Apache PDFBox / Apache POI)
      ↓
Text Chunking (512 tokens, 50 token overlap)
      ↓
Embedding Generation (text-embedding-ada-002, 1536 dims)
      ↓
Upsert to Pinecone / pgvector with metadata
      ↓
Store document metadata in PostgreSQL
```

### Query Pipeline
```
User Question
      ↓
Embed Question (text-embedding-ada-002)
      ↓
Similarity Search in Vector DB (top-5 chunks, cosine similarity)
      ↓
Build Prompt = System Prompt + Context Chunks + User Question
      ↓
GPT-4o Completion (streaming via SSE)
      ↓
Stream response tokens to React frontend
```

---

## 🧪 Running Tests

```bash
cd backend
./mvnw test                    # All tests
./mvnw test -pl :rag-tests     # RAG-specific tests
```

Test coverage includes:
- Unit tests for ingestion and RAG services (Mockito)
- Integration tests with TestContainers (PostgreSQL + pgvector)
- Controller tests with MockMvc

---

## 🌐 API Reference

### Authentication
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/auth/register` | Register new user |
| POST | `/api/auth/login` | Login, returns JWT |

### Documents
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/documents/upload` | Upload PDF/DOCX |
| GET | `/api/documents` | List user's documents |
| DELETE | `/api/documents/{id}` | Delete document + vectors |

### Chat
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/chat/ask` | Ask a question (streaming SSE) |
| GET | `/api/chat/history/{docId}` | Get chat history |

---

## 🐳 Docker Compose Services

```yaml
services:
  backend:   Spring Boot app (port 8080)
  frontend:  React/Nginx (port 3000)
  postgres:  PostgreSQL + pgvector extension
  redis:     Session cache
  kafka:     Async document ingestion
  zookeeper: Kafka dependency
```

---

## ☁️ AWS Deployment

```bash
# Build and push Docker images
docker build -t ai-doc-assistant-backend ./backend
docker build -t ai-doc-assistant-frontend ./frontend

# On EC2 instance
git clone https://github.com/YOUR_USERNAME/ai-doc-assistant.git
cd ai-doc-assistant
# Set environment variables
docker-compose -f docker-compose.prod.yml up -d
```

---

## 🤝 Contributing

1. Fork the repo
2. Create your feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

---

## 📄 License

MIT License — see [LICENSE](LICENSE) for details.

---

## 👩‍💻 Author

**Mitali Verma** — AI Java Developer  
[LinkedIn](https://linkedin.com/in/mitali-verma-615916204) · [GitHub](https://github.com/YOUR_USERNAME)

> *Built to demonstrate end-to-end GenAI engineering: LLMs, RAG pipelines, Vector Databases, and production Spring Boot microservices.*
