package com.merchant.ai.assistant;

public record ToolResult<T>(
        T data,
        boolean success,
        String toolName,
        String errorMessage
) {
    public static <T> ToolResult<T> success(String toolName, T data) {
        return new ToolResult<>(data, true, toolName, null);
    }

    public static <T> ToolResult<T> failure(String toolName, String errorMessage) {
        return new ToolResult<>(null, false, toolName, errorMessage);
    }
}
