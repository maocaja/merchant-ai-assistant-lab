package com.merchant.ai.observability;

import java.util.Optional;

public interface AgentTraceRepository {

    void save(AgentTrace trace);

    Optional<AgentTrace> findByConversationId(String conversationId);
}
