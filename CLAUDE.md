# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Educational lab (Spring Boot 3.4 / Java 21) modeling an **AI agent for merchants/fintech**. A `/chat` endpoint answers natural-language questions by routing them to one of three resolution strategies: live **tools** (operational data), **RAG** (documentation), or a controlled "unsupported" reply. The codebase is built in numbered **etapas** (stages); the root `README.md` contains an extensive stage-by-stage study guide and interview Q&A — read it for the "why" behind each piece.

## Commands

```bash
# Run (keyword-fallback mode — no LLM, default)
./mvnw spring-boot:run

# Run with the LLM intent classifier active (OpenAI)
OPENAI_API_KEY=sk-... MERCHANT_AI_ENABLED=true ./mvnw spring-boot:run

# Run under a profile (aws = JDBC DataSource + probes; bedrock = Bedrock Converse instead of OpenAI)
./mvnw spring-boot:run -Dspring-boot.run.profiles=bedrock

# Build a jar
./mvnw clean package

# All tests
./mvnw test

# A single test class / method
./mvnw test -Dtest=ParallelSettlementAnalyzerTest
./mvnw test -Dtest=AssistantServiceFallbackTest#fallsBackWhenAiUnavailable

# Local stack (app + PostgreSQL 16)
docker compose up --build

# Smoke test
curl http://localhost:8080/health/simple
curl -X POST http://localhost:8080/chat -H "Content-Type: application/json" \
  -d '{"merchantId":"merchant-001","message":"¿Cuánto vendí hoy?"}'
```

Tests **never call OpenAI** — they mock `LlmIntentClassifier` / `OpenAiIntentClassifier` and exercise the keyword fallback path, so CI has no external dependency.

## Architecture (the parts that span multiple files)

**Dual-mode execution is the central design.** `AssistantService` (`assistant/`) is a facade that chooses at request time between two full implementations:
- `AiAssistantService` — used only when `merchant.ai.enabled=true` *and* the bean is resolvable (`ObjectProvider` + `MerchantAiAvailability`, gated by a real `OPENAI_API_KEY`). The LLM **only classifies intent**; tools are still invoked from Java.
- `KeywordAssistantService` — deterministic fallback using `IntentRouter` keyword matching.

Default config keeps AI disabled, so the app runs fully offline. Everything degrades to the keyword path.

**Intent → Handler is a Strategy registry.** `IntentHandlerRegistry` auto-collects every `IntentHandler` bean into a `Map<IntentType, IntentHandler>`. To add a capability you add an `IntentType` enum value and a handler bean — no switch statements to edit. The registry also resolves `toolsUsed()` / `ragUsed()` per intent for tracing.

**`ChatResponse.source` encodes *how* the answer was produced** (`FAKE_ROUTER`, `TOOL`, `RAG`, `LLM`, `PARALLEL`). It is the key to reading both behavior and observability — a 200 OK with partial or unsupported data is only visible through `source` + the trace, not the HTTP status.

**Parallel + resilient tool execution** (`SETTLEMENT_EXPLANATION` intent → `ParallelSettlementAnalyzer`): three tools run concurrently on a **dedicated** `settlementAnalysisExecutor` (Bulkhead pattern, see `config/AsyncConfiguration`), each wrapped by `ResilientToolExecutor` (Resilience4j retry + per-tool circuit breaker) and bounded by `CompletableFuture.orTimeout`. Failures are converted to `ToolResult.failure` rather than thrown, which is what enables **partial responses** (`partialData`). Tunables live under `merchant.parallel.*` and `merchant.resilience.*`.

**Tools are interface + fake implementation** (`tools/`): `FakeSalesTool` etc. implement `SalesTool` etc. The agent never touches SQL — tools are the controlled, swappable boundary to real systems (replace `Fake*` with an API client without touching orchestration).

**RAG is pluggable** (`rag/`): `KnowledgeSearchService` has a keyword implementation now and `EmbeddingService` / `VectorKnowledgeSearchService` contracts for a future pgvector backend. Docs are ingested from `docs/*.md` at startup (or synced from S3 via `S3RagDocumentSyncService`); `RagAnswerService` returns chunk content + `sourceDocuments` **without an LLM generation step**, deliberately avoiding hallucination.

**Observability is agent-aware** (`observability/`): every `/chat` emits an `AgentTrace` (intent, source, tools called, RAG docs, latency, status, model, est. tokens) via `AgentTraceService`, queryable at `GET /agent-traces/{conversationId}`. A `CorrelationIdFilter` propagates `X-Correlation-Id` through MDC into structured JSON (logstash) logs; Micrometer publishes `agent.chat.*` metrics. Trace storage has `InMemory` and `Jdbc` repository implementations.

**Configuration is typed and env-driven.** `merchant.*` properties bind to `@ConfigurationProperties` classes in `config/` (`MerchantAiProperties`, `RagProperties`, `ResilienceProperties`, `MerchantInternalProperties`). Behavior is toggled by env vars, not code changes.

## Profiles & deployment

- `application.yml` — default/local (AI disabled, keyword fallback).
- `application-aws.yml` — JDBC DataSource + container probes for ECS/EKS.
- `application-bedrock.yml` — swaps OpenAI for `spring-ai-starter-model-bedrock-converse`.

`infra/` holds real IaC: `eks/` (K8s manifests), `ecs/` (Fargate task def), and `lambda/rag-doc-changed/` (event-driven RAG re-index on S3 change). `scripts/` contains Windows/PowerShell deploy & teardown helpers. See `README_AWS.md`, `README_ETAPA8.md`+ and `docs/runbooks/` for the deployment story.
