package com.g105.prms_backend.util;

import java.security.SecureRandom;

public final class PasswordGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnpqrstuvwxyz";
    private static final String DIGIT = "23456789";
    private static final String SPECIAL = "!@#$%&*";

    /**
     * Mật khẩu MẶC ĐỊNH cấp cho tài khoản do HR tạo (thêm tay hoặc import Excel).
     * Theo yêu cầu vận hành: dùng một mật khẩu cố định dễ bàn giao, nhân viên tự
     * đổi lại sau lần đăng nhập đầu. {@link #generate()} vẫn giữ nguyên cho các
     * luồng khác (vd reset mật khẩu) cần chuỗi ngẫu nhiên.
     */
    public static final String DEFAULT_PASSWORD = "123456";

    private PasswordGenerator() {
    }

    public static String generate() {
        String all = UPPER + LOWER + DIGIT + SPECIAL;
        StringBuilder sb = new StringBuilder();
        sb.append(UPPER.charAt(RANDOM.nextInt(UPPER.length())));
        sb.append(LOWER.charAt(RANDOM.nextInt(LOWER.length())));
        sb.append(DIGIT.charAt(RANDOM.nextInt(DIGIT.length())));
        sb.append(SPECIAL.charAt(RANDOM.nextInt(SPECIAL.length())));
        for (int i = 0; i < 8; i++) {
            sb.append(all.charAt(RANDOM.nextInt(all.length())));
        }
        for (int i = sb.length() - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char tmp = sb.charAt(i);
            sb.setCharAt(i, sb.charAt(j));
            sb.setCharAt(j, tmp);
        }
        return sb.toString();
    }
}
