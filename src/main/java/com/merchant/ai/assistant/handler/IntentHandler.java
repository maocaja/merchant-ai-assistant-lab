package com.merchant.ai.assistant.handler;

import com.merchant.ai.assistant.IntentType;
import com.merchant.ai.chat.ChatRequest;
import com.merchant.ai.chat.ChatResponse;

import java.util.List;

public interface IntentHandler {

    IntentType intent();

    List<String> toolsUsed();

    boolean ragUsed();

    ChatResponse handle(ChatRequest request, IntentType intent, IntentResponseOptions options);
}
