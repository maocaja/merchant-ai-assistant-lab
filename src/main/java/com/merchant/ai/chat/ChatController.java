package com.merchant.ai.chat;

import com.merchant.ai.assistant.AssistantService;
import com.merchant.ai.observability.AgentTraceService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private final AssistantService assistantService;
    private final AgentTraceService agentTraceService;

    public ChatController(AssistantService assistantService, AgentTraceService agentTraceService) {
        this.assistantService = assistantService;
        this.agentTraceService = agentTraceService;
    }

    @PostMapping
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        long startedAt = System.currentTimeMillis();
        try {
            ChatResponse response = assistantService.chat(request);
            agentTraceService.recordSuccess(request, response, elapsed(startedAt));
            return response;
        } catch (RuntimeException ex) {
            agentTraceService.recordError(request, elapsed(startedAt), "UNEXPECTED_ERROR", ex);
            throw ex;
        }
    }

    private long elapsed(long startedAt) {
        return System.currentTimeMillis() - startedAt;
    }
}
