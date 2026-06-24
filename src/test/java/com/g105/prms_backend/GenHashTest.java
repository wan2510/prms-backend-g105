package com.g105.prms_backend;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class GenHashTest {

    @Test
    void generateHashes() {
        var encoder = new BCryptPasswordEncoder();
        String[][] accounts = {
            {"admin01",    "Admin@123"},
            {"director01", "Director@123"},
            {"rm01",       "Rm@123456"},
            {"pm01",       "Pm01@123"},
            {"pm02",       "Pm02@123"},
            {"tl01",       "Tl01@123"},
            {"tl02",       "Tl02@123"},
            {"staff01",    "Staff01@123"},
            {"staff02",    "Staff02@123"},
            {"hr01",       "Hr01@123"},
        };
        for (String[] acc : accounts) {
            String hash = encoder.encode(acc[1]);
            System.out.printf(
                "UPDATE UserAccount SET password_hash='%s' WHERE username='%s';%n",
                hash, acc[0]
            );
        }
    }
}