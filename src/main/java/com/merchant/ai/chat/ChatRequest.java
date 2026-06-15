package com.merchant.ai.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @NotBlank(message = "merchantId is required")
        String merchantId,

        @NotBlank(message = "message is required")
        @Size(max = 500, message = "message must be at most 500 characters")
        String message
) {
}
