package com.rikkei.express.config;

import com.rikkei.express.tool.ArchiveRequest;
import com.rikkei.express.tool.ArchiveResponse;
import io.modelcontextprotocol.client.McpSyncClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.InMemoryChatMemory;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.function.Function;

/**
 * SS13-BT03 - Gộp tất cả Tool (2 MCP Server + Custom Tool) vào Spring AI ChatClient.
 *
 * - toFunctionCallbacks() trên McpSyncClient tự chuyển MCP Tools thành FunctionCallback.
 * - defaultTools() đăng ký toàn bộ tools cho ChatClient.
 * - Xử lý Tool Name Collision bằng gắn tiền tố namespace: postgres_ / fs_.
 */
@Configuration
public class McpToolRegistryConfig {

    private static final Logger log = LoggerFactory.getLogger(McpToolRegistryConfig.class);

    @Bean
    public ChatClient chatClient(
            ChatClient.Builder chatClientBuilder,
            McpSyncClient postgresMcpClient,
            McpSyncClient filesystemMcpClient,
            Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool) {

        log.info("=== Registering tools into ChatClient ===");

        // 1. Chuyển MCP Tools (McpSyncClient) thành FunctionCallback (ToolCallback)
        List<ToolCallback> postgresRaw = McpToolUtils.toFunctionCallbacks(postgresMcpClient);
        List<ToolCallback> filesystemRaw = McpToolUtils.toFunctionCallbacks(filesystemMcpClient);

        // 1b. Gắn tiền tố namespace để chống xung đột tên công cụ
        List<ToolCallback> postgresCallbacks = ToolNameNamespaceUtils.prefixNamespaces(postgresRaw, "postgres_");
        List<ToolCallback> filesystemCallbacks = ToolNameNamespaceUtils.prefixNamespaces(filesystemRaw, "fs_");

        postgresCallbacks.forEach(t -> log.info("REGISTERED MCP POSTGRES TOOL    : {}", t.getToolDefinition().name()));
        filesystemCallbacks.forEach(t -> log.info("REGISTERED MCP FILESYSTEM TOOL : {}", t.getToolDefinition().name()));

        // 2. Custom Tool nội bộ: bọc Function thành ToolCallback (đặt tên "archiveOldLogs")
        ToolCallback customArchive = McpToolCallbackHelper.asTool("archiveOldLogs", archiveOldLogsTool);
        log.info("REGISTERED CUSTOM TOOL            : {}", customArchive.getToolDefinition().name());

        // 3. Gộp toàn bộ tools (MCP x2 + Custom) vào danh sách chung rồi đăng ký vào defaultTools()
        List<ToolCallback> allTools = new java.util.ArrayList<>();
        allTools.add(customArchive);
        allTools.addAll(postgresCallbacks);
        allTools.addAll(filesystemCallbacks);

        return chatClientBuilder
                .defaultSystem("You are RikkeiExpress logistics operations assistant.")
                .defaultTools(allTools.toArray(new ToolCallback[0]))
                .build();
    }

    /** Hỗ trợ InMemory chat memory (tuỳ chọn). */
    @Bean
    public InMemoryChatMemory inMemoryChatMemory() {
        return new InMemoryChatMemory();
    }
}