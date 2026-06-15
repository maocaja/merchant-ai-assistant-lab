package com.merchant.ai.observability;

import com.merchant.ai.assistant.IntentType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcAgentTraceRepositoryTest {

    @Test
    void joinsAndSplitsListsWithPipeDelimiter() {
        assertThat(JdbcAgentTraceRepository.joinList(List.of("SalesTool", "SettlementTool")))
                .isEqualTo("SalesTool|SettlementTool");
        assertThat(JdbcAgentTraceRepository.splitList("devoluciones.md|comisiones.md"))
                .containsExactly("devoluciones.md", "comisiones.md");
        assertThat(JdbcAgentTraceRepository.splitList("")).isEmpty();
        assertThat(JdbcAgentTraceRepository.joinList(null)).isEmpty();
    }
}
