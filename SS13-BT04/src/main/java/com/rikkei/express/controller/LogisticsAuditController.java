package com.rikkei.express.controller;

import com.rikkei.express.audit.AuditApiResponse;
import com.rikkei.express.audit.AuditRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


/**
 * SS13-BT04 - REST Controller điều phối Agent phân tích & đối soát bưu cục.
 *
 * POST /api/v1/logistics/audit-post-office
 * Body: {"postOfficeCode": "HN-01"}
 */
@RestController
@RequestMapping("/api/v1/logistics")
public class LogisticsAuditController {

    private static final Logger log = LoggerFactory.getLogger(LogisticsAuditController.class);

    /** Giới hạn số lượt gọi công cụ tối đa - Infinite Tool Loop Guard. */
    static final int MAX_ITERATIONS = 8;

    private final ChatClient chatClient;

    public LogisticsAuditController(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder
                .defaultAdvisors(new SimpleLoggerAdvisor())   // log từng tool call
                .defaultAdvisors(new MaxIterationToolAdvisor(MAX_ITERATIONS))
                .build();
    }

    /** System Prompt điều phối chu trình 4 bước của Agent Loop. */
    private static final String AGENT_SYSTEM_PROMPT = """
            Bạn là kế toán viên kiểm toán bưu cục của RikkeiExpress.
            Bạn phải thực hiện ĐÚNG theo chu trình 4 bước sau cho bưu cục được chỉ định
            (mã bưu cục, ví dụ HN-01).

            BƯỚC 1 - Đọc log sự cố:
              Dùng FileSystem MCP tool fs_read_text_file để đọc file
              C:/data/logistics/logs/daily_incidents.log.

            BƯỚC 2 - Bóc tách & Lọc an toàn:
              Bóc tách các dòng đơn hàng thuộc bưu cục chỉ định và có trạng thái DELAYED.
              Đếm số lượng, ghi chú tracking code và lý do trễ.
              KHÔNG tiết lộ thông tin cá nhân (PII): che giấu số điện thoại và viết tắt họ tên.

            BƯỚC 3 - Đối soát DB:
              Dùng Postgres MCP tool postgres_run_sql để chạy truy vấn SELECT an toàn
              trên bảng deliveries để lấy thông tin người nhận, địa chỉ và nhân viên giao hàng
              (shipper) cho các tracking code bị trễ.
              Từ chối chạy bất kỳ câu lệnh không phải SELECT và mọi lệnh vi phạm lọc SQL.

            BƯỚC 4 - Xuất báo cáo & Dọn dẹp:
              Dùng FileSystem MCP tool fs_write_file để ghi file báo cáo vào
              C:/data/logistics/reports/<POST_OFFICE>_audit_report.md (Markdown).
              Sau đó gọi archiveOldLogs để nén các file log cũ đã xử lý.
              Trả về tóm tắt kết quả kiểm toán bằng tiếng Việt.

            Quy tắc bắt buộc:
            - Mỗi bước chỉ gọi tối đa 2 lượt tool. Tổng lượt gọi tool không vượt quá 8.
            - Nếu thiếu thông tin, dừng lại và báo rõ, không bịa dữ liệu.
            - Luôn trả về kết quả theo JSON gồm postOfficeCode, totalDelayedOrders,
              reportFilePath, archiveStatus, aiSummary.
            """;

    /**
     * POST /api/v1/logistics/audit-post-office
     */
    @PostMapping("/audit-post-office")
    public AuditApiResponse auditPostOffice(@RequestBody AuditRequest request) {
        long start = System.currentTimeMillis();
        String postOfficeCode = request.postOfficeCode();
        log.info("Audit requested for post office: {}", postOfficeCode);

        String summary = chatClient.prompt()
                .system(AGENT_SYSTEM_PROMPT)
                .user(u -> u.text("Thực hiện kiểm toán bưu cục {code}, sau đó ghi báo cáo.")
                        .param("code", postOfficeCode))
                .call()
                .content();

        long elapsed = System.currentTimeMillis() - start;

        AuditApiResponse response = new AuditApiResponse(
                postOfficeCode,
                countDelayedOrders(summary),
                "C:/data/logistics/reports/" + postOfficeCode + "_audit_report.md",
                resolveArchiveStatus(summary),
                elapsed,
                summary
        );
        log.info("Audit completed in {} ms for post office {}", elapsed, postOfficeCode);
        return response;
    }

    /** Tách số đơn trễ từ câu trả lời Agent (fallback: parse từ summary). */
    private int countDelayedOrders(String summary) {
        try {
            var m = java.util.regex.Pattern.compile("(\\d+)\\s+đơn trễ|totalDelayedOrders[:=]\\s*(\\d+)")
                    .matcher(summary == null ? "" : summary);
            if (m.find()) {
                return Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private String resolveArchiveStatus(String summary) {
        if (summary != null && (summary.toLowerCase().contains("success") || summary.contains("thành công"))) {
            return "SUCCESS";
        }
        return "PENDING";
    }

    /* ------------------------------------------------------------------ */
    /* Infinite Tool Loop Guard - chặn vòng lặp gọi tool vô hạn            */
    /* ------------------------------------------------------------------ */
    private static class MaxIterationToolAdvisor implements org.springframework.ai.chat.client.advisor.api.Advisor {

        private final int maxIterations;

        MaxIterationToolAdvisor(int maxIterations) {
            this.maxIterations = maxIterations;
        }

        @Override
        public org.springframework.ai.chat.client.advisor.api.AdvisedResponse aroundCall(
                org.springframework.ai.chat.client.advisor.api.AdvisedRequest request,
                org.springframework.ai.chat.client.advisor.api.CallAdvisorChain chain) {

            // Đếm số lượt tool responses đã tích lũy trong chuỗi message của lần gọi này
            int iteration = countExistingToolResponses(request);
            log.debug("Agent context carries {} tool iterations so far (max {})", iteration, maxIterations);

            if (iteration >= maxIterations) {
                throw new IllegalStateException(
                        "Infinite Tool Loop Guard: exceeded max tool iterations (" + maxIterations + ")");
            }
            return chain.nextAroundCall(request);
        }

        @Override
        public org.springframework.ai.chat.client.advisor.api.AdvisedResponse aroundStream(
                org.springframework.ai.chat.client.advisor.api.AdvisedRequest request,
                org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain chain) {
            return chain.nextAroundStream(request);
        }

        /** Đếm các ToolResponse đã xuất hiện trong context của request. */
        private static int countExistingToolResponses(
                org.springframework.ai.chat.client.advisor.api.AdvisedRequest request) {

            if (request.advisedRequest().messages() == null) {
                return 0;
            }
            int count = 0;
            for (org.springframework.ai.chat.messages.Message msg : request.advisedRequest().messages()) {
                if (msg instanceof org.springframework.ai.chat.messages.ToolResponseMessage) {
                    count++;
                }
            }
            return count;
        }
    }
}