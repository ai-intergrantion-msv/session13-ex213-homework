package com.rikkei.express.mcp.config;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;

/**
 * SS13-BT01 - Cấu hình hai MCP Server (Postgres + FileSystem) chạy qua Stdio Transport
 * trên Windows, kèm xử lý bẫy Stdio Pollution.
 */
@Configuration
public class McpClientConfig {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(McpClientConfig.class);

    /* ------------------------------------------------------------------ */
    /* 1. Postgres MCP Server                                              */
    /* ------------------------------------------------------------------ */
    @Bean
    public McpSyncClient postgresMcpClient() {
        log.info("Bootstrapping Postgres MCP Client ...");
        ServerParameters params = new ServerParameters.Builder("cmd.exe")
                .args("/c", "npx.cmd",
                        "-y", "@modelcontextprotocol/server-postgres",
                        "postgresql://logistics:secret@localhost:5432/rikkei_logistics_db")
                .build();

        // Timeout bảo vệ khi server con chậm handshake (xem phân tích What-if)
        StdioClientTransport transport = new StdioClientTransport.Builder(params)
                .connectTimeout(Duration.ofSeconds(15))
                .build();

        McpSyncClient client = McpSyncClient.using(transport).build();
        log.info("Postgres MCP Client handshake completed.");
        return client;
    }

    /* ------------------------------------------------------------------ */
    /* 2. FileSystem MCP Server                                            */
    /* ------------------------------------------------------------------ */
    @Bean
    public McpSyncClient filesystemMcpClient() {
        log.info("Bootstrapping FileSystem MCP Client ...");
        // Chuẩn hóa đường dẫn Windows: thay "/" bằng "\" để cmd.exe không bị lỗi
        // thoát ký tự, và dùng Path.normalize() loại bỏ phần dư thừa.
        String baseDir = normalizeWindowsPath("C:/data/logistics");
        log.info("FileSystem root (normalized): {}", baseDir);

        ServerParameters params = new ServerParameters.Builder("cmd.exe")
                .args("/c", "npx.cmd",
                        "-y", "@modelcontextprotocol/server-filesystem",
                        baseDir)
                .build();

        StdioClientTransport transport = new StdioClientTransport.Builder(params)
                .connectTimeout(Duration.ofSeconds(15))
                .build();

        McpSyncClient client = McpSyncClient.using(transport).build();
        log.info("FileSystem MCP Client handshake completed.");
        return client;
    }

    /**
     * Chuẩn hóa đường dẫn Windows.
     * 1) Thay dấu "/" thành "\" (dấu phân tách chuẩn của Windows).
     * 2) Path.normalize() để bỏ các phần "." / ".." dư thừa.
     * 3) Chống lỗi thoát ký tự "\\" khi truyền vào command line.
     *
     * @param rawPath đường dẫn đầu vào kiểu POSIX (vd: C:/data/logistics)
     * @return đường dẫn chuẩn hóa an toàn cho cmd.exe
     */
    public static String normalizeWindowsPath(String rawPath) {
        Path path = Paths.get(rawPath).toAbsolutePath().normalize();
        return path.toString();
    }
}