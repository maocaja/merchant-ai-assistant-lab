package com.merchant.ai.observability;

import com.merchant.ai.assistant.handler.IntentHandlerRegistry;
import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.assistant.ResponseSources;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;
import com.merchant.ai.config.MerchantAiConfiguration.MerchantAiAvailability;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class AgentTraceService {

    private static final Logger log = LoggerFactory.getLogger(AgentTraceService.class);

    private final AgentTraceRepository agentTraceRepository;
    private final AgentMetrics agentMetrics;
    private final IntentHandlerRegistry intentHandlerRegistry;
    private final MerchantAiAvailability merchantAiAvailability;
    private final String modelName;

    public AgentTraceService(
            AgentTraceRepository agentTraceRepository,
            AgentMetrics agentMetrics,
            IntentHandlerRegistry intentHandlerRegistry,
            MerchantAiAvailability merchantAiAvailability,
            @Value("${spring.ai.openai.chat.options.model:gpt-4o-mini}") String modelName
    ) {
        this.agentTraceRepository = agentTraceRepository;
        this.agentMetrics = agentMetrics;
        this.intentHandlerRegistry = intentHandlerRegistry;
        this.merchantAiAvailability = merchantAiAvailability;
        this.modelName = modelName;
    }

    public AgentTrace recordSuccess(ChatRequest request, ChatResponse response, long latencyMs) {
        AgentTrace trace = buildTrace(request, response, latencyMs, TraceStatus.SUCCESS, null);
        trace.setStatus(AgentTraceMetadataResolver.resolveStatus(response));
        trace.setErrorCode(AgentTraceMetadataResolver.resolveErrorCode(response));
        return persist(trace);
    }

    public AgentTrace recordControlled(ChatRequest request, ChatResponse response, long latencyMs, String errorCode) {
        AgentTrace trace = buildTrace(request, response, latencyMs, TraceStatus.CONTROLLED, errorCode);
        return persist(trace);
    }

    public AgentTrace recordError(ChatRequest request, long latencyMs, String errorCode, Exception exception) {
        AgentTrace trace = new AgentTrace();
        trace.setConversationId(UUID.randomUUID().toString());
        trace.setCorrelationId(CorrelationIdContext.get());
        trace.setMerchantId(request.merchantId());
        trace.setIntent(IntentType.UNSUPPORTED);
        trace.setSource("FALLBACK");
        trace.setToolsCalled(java.util.List.of());
        trace.setRagUsed(false);
        trace.setSourceDocuments(java.util.List.of());
        trace.setLatencyMs(latencyMs);
        trace.setStatus(TraceStatus.ERROR);
        trace.setErrorCode(errorCode);
        trace.setCreatedAt(Instant.now());
        return persist(trace);
    }

    public Optional<AgentTrace> findByConversationId(String conversationId) {
        return agentTraceRepository.findByConversationId(conversationId);
    }

    private AgentTrace buildTrace(ChatRequest request, ChatResponse response, long latencyMs, TraceStatus defaultStatus, String errorCode) {
        AgentTrace trace = new AgentTrace();
        trace.setConversationId(response.conversationId());
        trace.setCorrelationId(CorrelationIdContext.get());
        trace.setMerchantId(request.merchantId());
        trace.setIntent(response.intent());
        trace.setSource(AgentTraceMetadataResolver.normalizeSource(response.source()));
        trace.setToolsCalled(intentHandlerRegistry.resolveToolsUsed(response.intent()));
        trace.setRagUsed(intentHandlerRegistry.resolveRagUsed(response.intent()));
        trace.setSourceDocuments(AgentTraceMetadataResolver.copySourceDocuments(response));
        trace.setLatencyMs(latencyMs);
        trace.setStatus(defaultStatus);
        trace.setErrorCode(errorCode);
        trace.setCreatedAt(Instant.now());

        if (llmClassificationUsed(response)) {
            trace.setModelName(modelName);
            trace.setEstimatedTokens(estimateTokens(request.message(), response.answer()));
        }

        return trace;
    }

    private boolean llmClassificationUsed(ChatResponse response) {
        return merchantAiAvailability.available()
                && !ResponseSources.FAKE_ROUTER.equals(response.source());
    }

    private Integer estimateTokens(String message, String answer) {
        int totalChars = message.length() + answer.length();
        if (totalChars == 0) {
            return 0;
        }
        return Math.max(1, totalChars / 4);
    }

    private AgentTrace persist(AgentTrace trace) {
        agentTraceRepository.save(trace);
        agentMetrics.recordChat(trace);
        enrichMdc(trace);
        log.info(
                "agent_chat_completed conversationId={} merchantId={} intent={} source={} toolsCalled={} ragUsed={} latencyMs={} status={} errorCode={}",
                trace.getConversationId(),
                trace.getMerchantId(),
                trace.getIntent(),
                trace.getSource(),
                trace.getToolsCalled(),
                trace.isRagUsed(),
                trace.getLatencyMs(),
                trace.getStatus(),
                trace.getErrorCode()
        );
        return trace;
    }

    private void enrichMdc(AgentTrace trace) {
        MDC.put("conversationId", trace.getConversationId());
        if (trace.getCorrelationId() != null) {
            MDC.put(CorrelationIdFilter.MDC_CORRELATION_ID, trace.getCorrelationId());
        }
    }
}
