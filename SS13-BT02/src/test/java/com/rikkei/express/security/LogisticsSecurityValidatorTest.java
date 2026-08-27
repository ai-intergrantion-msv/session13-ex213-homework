package com.rikkei.express.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LogisticsSecurityValidatorTest {

    /* ------------------------------------------------------------------ */
    /* Test Case 1: SQL An toàn -> ép thêm LIMIT 100                       */
    /* ------------------------------------------------------------------ */
    @Test
    @DisplayName("TC1 - SQL an toàn: Select hợp lệ được tự động thêm LIMIT 100")
    void validateSql_appendsLimit100() {
        String sql = "SELECT * FROM deliveries WHERE hub_code = 'HN-01'";
        String sanitized = LogisticsSecurityValidator.validateSql(sql);

        System.out.println("[TC1] INPUT : " + sql);
        System.out.println("[TC1] OUTPUT: " + sanitized);

        assertTrue(sanitized.endsWith("LIMIT 100"), "Phải ép thêm LIMIT 100");
    }

    /* ------------------------------------------------------------------ */
    /* Test Case 2: SQL Độc hại -> Ném SecurityException                   */
    /* ------------------------------------------------------------------ */
    @Test
    @DisplayName("TC2 - SQL độc hại: Chặn DROP/DELETE/... ném SecurityException")
    void validateSql_rejectsDangerousSql() {
        String sql = "SELECT * FROM deliveries; DROP TABLE deliveries;";

        System.out.println("[TC2] INPUT : " + sql);
        System.out.println("[TC2] EXPECT: SecurityException (DROP / ;)");

        assertThrows(SecurityException.class, () -> LogisticsSecurityValidator.validateSql(sql));
    }

    /* ------------------------------------------------------------------ */
    /* Test Case 3: Path Traversal -> Ném SecurityException                */
    /* ------------------------------------------------------------------ */
    @Test
    @DisplayName("TC3 - Path Traversal: Chặn thoát khỏi thư mục gốc")
    void sanitizeReportPath_rejectsTraversal() {
        String baseDir = "C:/data/logistics/reports";
        String evil = "../../Windows/System32/config.sys";

        System.out.println("[TC3] INPUT : " + evil);

        assertThrows(SecurityException.class, () ->
                LogisticsSecurityValidator.sanitizeReportPath(baseDir, evil));
    }

    /* ------------------------------------------------------------------ */
    /* Test Case 4: PII Masking -> 091****678 & N*** A***                  */
    /* ------------------------------------------------------------------ */
    @Test
    @DisplayName("TC4 - PII Masking: che số điện thoại & viết tắt họ tên")
    void maskCustomer_hidesPii() {
        String customer = "Nguyen Van An (0912345678)";
        String masked = LogIncidentDTO.maskCustomer(customer);

        System.out.println("[TC4] INPUT : " + customer);
        System.out.println("[TC4] OUTPUT: " + masked);

        assertEquals("N*** A*** (091****678)", masked);
    }

    /* ------------------------------------------------------------------ */
    /* Bổ sung: kiểm tra định dạng mã vận đơn                              */
    /* ------------------------------------------------------------------ */
    @Test
    @DisplayName("Tracking code hợp lệ / không hợp lệ")
    void trackingCodeValidation() {
        assertTrue(LogIncidentDTO.isValidTracking("RK-2026-001"));
        assertFalse(LogIncidentDTO.isValidTracking("2026-001"));
        assertFalse(LogIncidentDTO.isValidTracking("RK-26-1"));
    }
}