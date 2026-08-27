package com.rikkei.express.security;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * SS13-BT02 - Bộ lọc phòng vệ 3 lớp:
 * 1. validateSql()       - chặn SQL Injection / câu lệnh không phải SELECT.
 * 2. sanitizeReportPath() - chặn Path Traversal.
 * 3. LogIncidentDTO      - bóc tách log có cấu trúc + che giấu PII.
 */
public final class LogisticsSecurityValidator {

    private static final Pattern SELECT_START = Pattern.compile("^\\s*SELECT\\s+", Pattern.CASE_INSENSITIVE);
    private static final String[] DANGEROUS_SQL = {
            "DROP", "DELETE", "UPDATE", "INSERT", "ALTER", "TRUNCATE", "--", ";"
    };

    private static final int MAX_LIMIT = 100;

    private LogisticsSecurityValidator() {
        // utility class
    }

    /* ================================================================== */
    /* Lớp 1: SQL Sanitization                                             */
    /* ================================================================== */

    /**
     * Bắt buộc câu lệnh là SELECT. Chặn mọi từ khóa nguy hiểm. Tự động thêm / ép về LIMIT 100.
     *
     * @param rawSql câu SQL gốc từ Agent hoặc prompt
     * @return SQL an toàn, luôn có LIMIT trong khoảng [1..100]
     * @throws SecurityException nếu vi phạm
     */
    public static String validateSql(String rawSql) {
        if (rawSql == null || rawSql.isBlank()) {
            throw new SecurityException("SQL is empty");
        }

        String sql = rawSql.trim();

        if (!SELECT_START.matcher(sql).find()) {
            throw new SecurityException("Only SELECT queries are allowed: " + sql);
        }

        String upper = sql.toUpperCase(Locale.ROOT);
        for (String forbidden : DANGEROUS_SQL) {
            if (upper.contains(forbidden)) {
                throw new SecurityException("Forbidden SQL keyword detected: " + forbidden);
            }
        }

        // Tự động thêm / ép LIMIT 100
        Pattern existingLimit = Pattern.compile("\\bLIMIT\\s+(\\d+)\\b", Pattern.CASE_INSENSITIVE);
        var matcher = existingLimit.matcher(sql);
        if (matcher.find()) {
            int requested = Integer.parseInt(matcher.group(1));
            if (requested > MAX_LIMIT) {
                sql = matcher.replaceFirst("LIMIT " + MAX_LIMIT);
            }
        } else {
            sql = sql + " LIMIT " + MAX_LIMIT;
        }

        return sql;
    }

    /* ================================================================== */
    /* Lớp 2: Path Traversal Defense                                      */
    /* ================================================================== */

    /**
     * Chuẩn hóa đường dẫn và chặn mọi nỗ lực thoát khỏi thư mục gốc.
     *
     * @param baseDir       thư mục gốc cho phép
     * @param userFileName  tên file do người dùng/Agent cung cấp
     * @return Path chuẩn hóa nằm trong baseDir
     * @throws SecurityException nếu Path Traversal
     */
    public static Path sanitizeReportPath(String baseDir, String userFileName) {
        Path base = Paths.get(baseDir).toAbsolutePath().normalize();

        if (userFileName.contains("..") || userFileName.contains("\\") || userFileName.contains("/")) {
            throw new SecurityException("Path Traversal attempt blocked: " + userFileName);
        }

        Path resolved = base.resolve(userFileName).normalize();
        if (!resolved.startsWith(base)) {
            throw new SecurityException("Path Traversal attempt blocked (escaped base): " + userFileName);
        }
        return resolved;
    }
}