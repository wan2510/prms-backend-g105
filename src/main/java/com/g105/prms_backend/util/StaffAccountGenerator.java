package com.g105.prms_backend.util;

import java.text.Normalizer;

/**
 * Sinh TÊN ĐĂNG NHẬP và MÃ NHÂN VIÊN tự động khi HR thêm nhân viên (UC-01), thay
 * cho việc HR gõ tay. Dùng chung cho cả thêm thủ công lẫn import Excel.
 *
 * <ul>
 *   <li><b>Username</b> = tên (chữ cuối) + chữ cái đầu của từng từ họ/đệm + số thứ
 *       tự. Ví dụ "Nguyễn Anh Quân" người thứ 31 → {@code quanna31}
 *       (quan + n + a + 31).</li>
 *   <li><b>Employee code</b> = TIỀN TỐ theo vai trò + "-" + số thứ tự 3 chữ số.
 *       Ví dụ vai trò PROJECT_MANAGER, người thứ 31 → {@code PM-031}.</li>
 * </ul>
 *
 * <p>Số thứ tự (seq) PHẢI lấy từ id nhân sự do DB tự tăng (an toàn khi hai HR tạo
 * cùng lúc), KHÔNG lấy {@code list.size()+1} ở tầng giao diện. Uniqueness cuối cùng
 * do service kiểm tra lại với DB; các hàm ở đây chỉ dựng chuỗi cơ sở.
 */
public final class StaffAccountGenerator {

    private StaffAccountGenerator() {
    }

    /** Ví dụ: ("Nguyễn Anh Quân", 31) → "quanna31". */
    public static String username(String fullName, int seq) {
        String[] parts = normalizeWords(fullName);
        if (parts.length == 0) {
            return "user" + seq;
        }
        String given = parts[parts.length - 1];
        StringBuilder initials = new StringBuilder();
        for (int i = 0; i < parts.length - 1; i++) {
            if (!parts[i].isEmpty()) {
                initials.append(parts[i].charAt(0));
            }
        }
        return given + initials + seq;
    }

    /** Ví dụ: ("PROJECT_MANAGER", 31) → "PM-031". */
    public static String employeeCode(String roleCode, int seq) {
        return rolePrefix(roleCode) + "-" + String.format("%03d", seq);
    }

    /** Tiền tố mã nhân viên theo vai trò hệ thống. */
    public static String rolePrefix(String roleCode) {
        if (roleCode == null) {
            return "STA";
        }
        switch (roleCode.trim().toUpperCase()) {
            case "PROJECT_MANAGER":
            case "PM":
                return "PM";
            case "RESOURCE_MANAGER":
            case "RM":
                return "RM";
            case "TEAM_LEAD":
            case "TL":
                return "TL";
            case "STAFF":
                return "STA";
            case "HR":
            case "HUMAN_RESOURCE":
                return "HR";
            case "DIRECTOR":
                return "DIR";
            case "ADMIN":
                return "ADM";
            default:
                String up = roleCode.replaceAll("[^A-Za-z]", "").toUpperCase();
                if (up.isEmpty()) {
                    return "STA";
                }
                return up.length() >= 3 ? up.substring(0, 3) : up;
        }
    }

    /** Bỏ dấu tiếng Việt, viết thường, tách theo khoảng trắng, bỏ ký tự không phải chữ. */
    private static String[] normalizeWords(String fullName) {
        if (fullName == null) {
            return new String[0];
        }
        String ascii = stripAccents(fullName).toLowerCase();
        ascii = ascii.replaceAll("[^a-z\\s]", " ").trim();
        if (ascii.isEmpty()) {
            return new String[0];
        }
        return ascii.split("\\s+");
    }

    private static String stripAccents(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD);
        n = n.replaceAll("\\p{M}+", "");
        // đ/Đ không bị NFD tách nên xử lý riêng.
        return n.replace("đ", "d").replace("Đ", "D");
    }
}
