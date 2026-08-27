package com.rikkei.express.security;

import java.util.regex.Pattern;

/**
 * SS13-BT02 - Bóc tách log có cấu trúc cho một sự cố giao hàng.
 *
 * Trường:
 * timestamp       - thời điểm sự cố
 * serviceName     - tên dịch vụ (vd: sorting-hub-hn, payment-service)
 * hubCode         - mã bưu cục (vd: HN-01)
 * trackingCode    - mã vận đơn chuẩn RK-\d{4}-\d{3}
 * maskedCustomer  - thông tin khách hàng đã che giấu PII
 * errorMessage    - thông điệp lỗi
 */
public record LogIncidentDTO(
        String timestamp,
        String serviceName,
        String hubCode,
        String trackingCode,
        String maskedCustomer,
        String errorMessage
) {

    private static final Pattern TRACKING_PATTERN = Pattern.compile("RK-\\d{4}-\\d{3}");

    /** Kiểm tra định dạng mã vận đơn chuẩn RK-XXXX-YYY. */
    public static boolean isValidTracking(String code) {
        return code != null && TRACKING_PATTERN.matcher(code).matches();
    }

    /**
     * Che giấu PII từ chuỗi khách hàng "Nguyen Van An (0912345678)".
     * - Số điện thoại: 0912345678 -> 091****678 (giữ 3 đầu, 3 cuối, ẩn 4 giữa).
     * - Họ tên: "Nguyen Van An" -> "N*** A***" (chỉ giữ viết tắt họ + tên).
     *
     * @param customerLine chuỗi gốc, vd: "Nguyen Van An (0912345678)"
     * @return chuỗi đã che PII, vd: "N*** A*** (091****678)"
     */
    public static String maskCustomer(String customerLine) {
        if (customerLine == null || customerLine.isBlank()) {
            return "";
        }

        // Bước 1: che số điện thoại
        String masked = customerLine.replaceAll("(\\b0\\d{2})\\d{4}(\\d{3}\\b)", "$1****$2");

        // Bước 2: tách phần tên (trước '(') và phần số điện thoại (trong ngoặc)
        String maskedPhone = "";
        int paren = masked.indexOf('(');
        if (paren >= 0) {
            maskedPhone = masked.substring(paren).trim(); // "(091****678)"
        }

        String namePortion = paren >= 0 ? masked.substring(0, paren).trim() : masked.trim();
        String maskedName = abbreviateName(namePortion);

        if (maskedPhone.isBlank()) {
            return maskedName;
        }
        return maskedName + " " + maskedPhone;
    }

    /** "Nguyen Van An" -> "N*** A***" (họ + tên, bỏ chữ lót). */
    private static String abbreviateName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].charAt(0) + "***";
        }
        return parts[0].charAt(0) + "*** " + parts[parts.length - 1].charAt(0) + "***";
    }
}