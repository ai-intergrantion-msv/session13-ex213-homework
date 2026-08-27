package com.rikkei.express.config;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;
import java.util.stream.Collectors;

/**
 * SS13-BT03 - Xử lý Tool Name Collision.
 *
 * Khi nhiều MCP Server trả về công cụ trùng tên (vd: cả postgres và filesystem cùng
 * có tool "read" / "query"), cần gắn tiền tố namespace để phân biệt trong ChatClient:
 *   postgres_query, postgres_read  (từ MCP Postgres)
 *   fs_read, fs_write              (từ MCP FileSystem)
 *
 * Cách làm: bọc mỗi ToolCallback gốc trong NamespacedToolCallback giữ nguyên runtime
 * nhưng đổi tên định nghĩa công cụ.
 */
public final class ToolNameNamespaceUtils {

    private ToolNameNamespaceUtils() {
    }

    public static List<ToolCallback> prefixNamespaces(List<ToolCallback> callbacks, String namespacePrefix) {
        return callbacks.stream()
                .map(cb -> new NamespacedToolCallback(cb, namespacePrefix))
                .collect(Collectors.toList());
    }

    /** Delegate nội bộ: ủy quyền gọi thực thi cho callback gốc, chỉ đổi tên hiển thị. */
    static final class NamespacedToolCallback implements ToolCallback {

        private final ToolCallback delegate;
        private final ToolDefinition renamed;

        NamespacedToolCallback(ToolCallback delegate, String namespacePrefix) {
            this.delegate = delegate;
            ToolDefinition original = delegate.getToolDefinition();
            this.renamed = new ToolDefinition(namespacePrefix + original.name(),
                    original.description(), original.inputSchema());
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return renamed;
        }

        @Override
        public String call(String toolInput) {
            return delegate.call(toolInput);
        }
    }
}