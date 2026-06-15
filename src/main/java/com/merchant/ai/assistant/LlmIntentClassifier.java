package com.merchant.ai.assistant;

public interface LlmIntentClassifier {

    IntentType classify(String merchantId, String message);
}
