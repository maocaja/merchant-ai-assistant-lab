package com.merchant.ai.observability;

import com.merchant.ai.assistant.IntentType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Repository
@ConditionalOnBean(DataSource.class)
public class JdbcAgentTraceRepository implements AgentTraceRepository {

    private static final String DELIMITER = "|";

    private final JdbcTemplate jdbcTemplate;

    public JdbcAgentTraceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void save(AgentTrace trace) {
        jdbcTemplate.update("""
                INSERT INTO agent_traces (
                    conversation_id, correlation_id, merchant_id, intent, source,
                    tools_called, rag_used, source_documents, latency_ms, status,
                    error_code, model_name, estimated_tokens, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (conversation_id) DO UPDATE SET
                    correlation_id = EXCLUDED.correlation_id,
                    merchant_id = EXCLUDED.merchant_id,
                    intent = EXCLUDED.intent,
                    source = EXCLUDED.source,
                    tools_called = EXCLUDED.tools_called,
                    rag_used = EXCLUDED.rag_used,
                    source_documents = EXCLUDED.source_documents,
                    latency_ms = EXCLUDED.latency_ms,
                    status = EXCLUDED.status,
                    error_code = EXCLUDED.error_code,
                    model_name = EXCLUDED.model_name,
                    estimated_tokens = EXCLUDED.estimated_tokens,
                    created_at = EXCLUDED.created_at
                """,
                trace.getConversationId(),
                trace.getCorrelationId(),
                trace.getMerchantId(),
                trace.getIntent().name(),
                trace.getSource(),
                joinList(trace.getToolsCalled()),
                trace.isRagUsed(),
                joinList(trace.getSourceDocuments()),
                trace.getLatencyMs(),
                trace.getStatus().name(),
                trace.getErrorCode(),
                trace.getModelName(),
                trace.getEstimatedTokens(),
                Timestamp.from(trace.getCreatedAt() != null ? trace.getCreatedAt() : Instant.now())
        );
    }

    @Override
    public Optional<AgentTrace> findByConversationId(String conversationId) {
        List<AgentTrace> traces = jdbcTemplate.query(
                "SELECT * FROM agent_traces WHERE conversation_id = ?",
                traceRowMapper(),
                conversationId
        );
        return traces.stream().findFirst();
    }

    private RowMapper<AgentTrace> traceRowMapper() {
        return (rs, rowNum) -> mapTrace(rs);
    }

    private AgentTrace mapTrace(ResultSet rs) throws SQLException {
        AgentTrace trace = new AgentTrace();
        trace.setConversationId(rs.getString("conversation_id"));
        trace.setCorrelationId(rs.getString("correlation_id"));
        trace.setMerchantId(rs.getString("merchant_id"));
        trace.setIntent(IntentType.valueOf(rs.getString("intent")));
        trace.setSource(rs.getString("source"));
        trace.setToolsCalled(splitList(rs.getString("tools_called")));
        trace.setRagUsed(rs.getBoolean("rag_used"));
        trace.setSourceDocuments(splitList(rs.getString("source_documents")));
        trace.setLatencyMs(rs.getLong("latency_ms"));
        trace.setStatus(TraceStatus.valueOf(rs.getString("status")));
        trace.setErrorCode(rs.getString("error_code"));
        trace.setModelName(rs.getString("model_name"));
        int tokens = rs.getInt("estimated_tokens");
        trace.setEstimatedTokens(rs.wasNull() ? null : tokens);
        Timestamp createdAt = rs.getTimestamp("created_at");
        if (createdAt != null) {
            trace.setCreatedAt(createdAt.toInstant());
        }
        return trace;
    }

    static String joinList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return String.join(DELIMITER, values);
    }

    static List<String> splitList(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split("\\|"))
                .filter(part -> !part.isBlank())
                .toList();
    }
}
