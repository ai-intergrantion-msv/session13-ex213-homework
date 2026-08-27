package com.rikkei.express.config;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;

import java.util.function.Function;

/**
 * Bộ tiện ích tạo ToolCallback không phụ thuộc JSON schema ảnh hưởng biên dịch.
 * (Sử dụng trong ví dụ code; trong phiên bản Spring AI chính thức có thể thay
 * bằng ToolCallbackResolver / MethodToolCallbackProvider.)
 */
public final class McpToolCallbackHelper {

    private McpToolCallbackHelper() {
    }

    public static <I, O> ToolCallback asTool(String name, Function<I, O> fn) {
        return FunctionToolCallback.builder(name, fn).build();
    }
}