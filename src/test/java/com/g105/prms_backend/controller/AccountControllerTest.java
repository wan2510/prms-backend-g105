package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;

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
import com.g105.prms_backend.model.dto.admin.AccountDto;
import com.g105.prms_backend.model.dto.admin.UpdateAccountRequest;
import com.g105.prms_backend.service.AccountAdminService;

/**
 * Slice test cho {@link AccountController} — chỉ routing/status/validate.
 * Logic (không tự khoá/vô hiệu hoá chính mình, không gỡ Admin cuối cùng...)
 * đã phủ ở AccountAdminServiceTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = AccountController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class AccountControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private AccountAdminService svc;

    @Test
    void list_returns200WithArray() throws Exception {
        when(svc.list()).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/admin/accounts"))
            .andExpect(status().isOk());
    }

    @Nested
    class UpdateRole {

        @Test
        void whenRoleCodeBlank_returns400() throws Exception {
            UpdateAccountRequest req = new UpdateAccountRequest();
            req.setRoleCode(""); // @NotBlank

            mockMvc.perform(put("/api/admin/accounts/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).updateRole(any(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            UpdateAccountRequest req = new UpdateAccountRequest();
            req.setRoleCode("TEAM_LEAD");
            when(svc.updateRole(eq(1), any())).thenReturn(
                AccountDto.builder().userId(1).roleCode("TEAM_LEAD").build());

            mockMvc.perform(put("/api/admin/accounts/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roleCode").value("TEAM_LEAD"));
        }
    }

    @Nested
    class LockAndToggle {

        @Test
        void lock_returns200() throws Exception {
            when(svc.lock(1)).thenReturn(AccountDto.builder().userId(1).status("LOCKED").build());

            mockMvc.perform(patch("/api/admin/accounts/{id}/lock", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LOCKED"));
        }

        @Test
        void toggleActive_returns200() throws Exception {
            when(svc.toggleActive(1)).thenReturn(AccountDto.builder().userId(1).status("DISABLED").build());

            mockMvc.perform(patch("/api/admin/accounts/{id}/toggle-active", 1))
                .andExpect(status().isOk());

            verify(svc).toggleActive(1);
        }
    }

    @Nested
    class ResetPassword {

        @Test
        void returns200WithTemporaryPasswordKey() throws Exception {
            when(svc.resetPassword(1)).thenReturn("Temp@1234");

            mockMvc.perform(patch("/api/admin/accounts/{id}/reset-password", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temporaryPassword").value("Temp@1234"));
        }
    }
}
