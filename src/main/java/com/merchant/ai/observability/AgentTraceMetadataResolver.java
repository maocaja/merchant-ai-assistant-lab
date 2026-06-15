package com.merchant.ai.observability;

import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.assistant.ResponseSources;
import com.merchant.ai.chat.ChatResponse;

import java.util.ArrayList;
import java.util.List;

public final class AgentTraceMetadataResolver {

    private AgentTraceMetadataResolver() {
    }

    public static String normalizeSource(String responseSource) {
        if (ResponseSources.FAKE_ROUTER.equals(responseSource)) {
            return "FALLBACK";
        }
        if (ResponseSources.PARALLEL.equals(responseSource)) {
            return "TOOL";
        }
        if (ResponseSources.TOOL.equals(responseSource)
                || ResponseSources.RAG.equals(responseSource)
                || ResponseSources.LLM.equals(responseSource)) {
            return responseSource;
        }
        return responseSource;
    }

    public static TraceStatus resolveStatus(ChatResponse response) {
        if (response.intent() == IntentType.UNSUPPORTED) {
            return TraceStatus.CONTROLLED;
        }
        if (response.partialData()) {
            return TraceStatus.CONTROLLED;
        }
        if (isControlledFailureAnswer(response.answer())) {
            return TraceStatus.CONTROLLED;
        }
        return TraceStatus.SUCCESS;
    }

    public static String resolveErrorCode(ChatResponse response) {
        if (response.intent() == IntentType.UNSUPPORTED) {
            return "UNSUPPORTED_INTENT";
        }
        if (response.partialData()) {
            return "PARTIAL_DATA";
        }
        if (response.answer().contains("No se pudo consultar")) {
            return "TOOL_UNAVAILABLE";
        }
        if (response.answer().contains("No se pudo consultar la información necesaria")) {
            return "ALL_TOOLS_FAILED";
        }
        if (response.answer().contains("No encontré información suficiente")) {
            return "RAG_NOT_FOUND";
        }
        return null;
    }

    private static boolean isControlledFailureAnswer(String answer) {
        List<String> controlledMarkers = List.of(
                "No se pudo consultar",
                "No encontré información suficiente",
                "no puedo ayudarte con esa consulta"
        );
        for (String marker : controlledMarkers) {
            if (answer.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    public static List<String> copySourceDocuments(ChatResponse response) {
        return new ArrayList<>(response.sourceDocuments());
    }
}
