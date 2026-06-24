package com.g105.prms_backend;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class test {
    @Test
void verifyHash() {
    var encoder = new BCryptPasswordEncoder();
    String hashFromDb = "$2a$10$vZ4Wc5Jol6xYwawz/xNunOqdMr3LuQO7yRkFEWPiXfLQMgNTJHxwu"; // paste hash từ DB vào đây
    System.out.println(encoder.matches("Admin@123", hashFromDb)); // phải in ra true
}
}
