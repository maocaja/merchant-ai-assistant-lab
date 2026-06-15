package com.merchant.ai.assistant.handler;

import com.merchant.ai.assistant.ResponseSources;

public record IntentResponseOptions(String unsupportedSource, String controlledSource) {

    public static IntentResponseOptions ai() {
        return new IntentResponseOptions(ResponseSources.LLM, ResponseSources.LLM);
    }

    public static IntentResponseOptions keyword() {
        return new IntentResponseOptions(ResponseSources.FAKE_ROUTER, null);
    }
}
