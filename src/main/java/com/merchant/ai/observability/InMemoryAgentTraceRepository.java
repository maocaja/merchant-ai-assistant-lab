package com.merchant.ai.observability;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
@ConditionalOnMissingBean(DataSource.class)
public class InMemoryAgentTraceRepository implements AgentTraceRepository {

    private final ConcurrentHashMap<String, AgentTrace> tracesByConversationId = new ConcurrentHashMap<>();

    @Override
    public void save(AgentTrace trace) {
        tracesByConversationId.put(trace.getConversationId(), trace);
    }

    @Override
    public Optional<AgentTrace> findByConversationId(String conversationId) {
        return Optional.ofNullable(tracesByConversationId.get(conversationId));
    }
}
