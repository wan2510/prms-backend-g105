package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.auth.LoginRequest;
import com.g105.prms_backend.model.dto.auth.LoginResponse;
import com.g105.prms_backend.service.AuthService;

/**
 * Slice test cho {@link AuthController}. Chỉ routing/status/validate — logic
 * đăng nhập, đếm sai, khoá/mở khoá đã phủ ở AuthServiceTest.
 *
 * <p>{@code /login} là endpoint công khai (không yêu cầu xác thực trước) nên
 * không cần lo về Authentication/principal như các controller trước.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = AuthController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class AuthControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private AuthService authService;

    @Nested
    class Login {

        @Test
        void whenUsernameBlank_returns400() throws Exception {
            LoginRequest req = new LoginRequest();
            req.setUsername("");
            req.setPassword("anything");

            mockMvc.perform(post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(authService, never()).login(any());
        }

        @Test
        void whenPasswordBlank_returns400() throws Exception {
            LoginRequest req = new LoginRequest();
            req.setUsername("staff01");
            req.setPassword("");

            mockMvc.perform(post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns200WithToken() throws Exception {
            LoginRequest req = new LoginRequest();
            req.setUsername("staff01");
            req.setPassword("correct-password");

            LoginResponse resp = LoginResponse.builder()
                .token("fake-jwt").role("STAFF").fullName("Nguyen Van A")
                .userId("1").staffId("10").avatar("N").build();
            when(authService.login(any())).thenReturn(resp);

            mockMvc.perform(post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("fake-jwt"))
                .andExpect(jsonPath("$.role").value("STAFF"));
        }
    }

    @Nested
    class UnlockAccount {

        @Test
        void returns204NoContent() throws Exception {
            mockMvc.perform(patch("/api/auth/accounts/{accountId}/unlock", 1))
                .andExpect(status().isNoContent());

            verify(authService).unlockAccount(1);
        }
    }
}
