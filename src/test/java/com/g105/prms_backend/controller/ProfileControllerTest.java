package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.g105.prms_backend.model.dto.profile.ChangePasswordRequest;
import com.g105.prms_backend.model.dto.profile.ProfileDto;
import com.g105.prms_backend.model.dto.profile.UpdateProfileRequest;
import com.g105.prms_backend.service.ProfileService;

/**
 * Slice test cho {@link ProfileController}. Không có @PreAuthorize theo role
 * cụ thể (mọi role đã đăng nhập đều truy cập được profile của chính mình).
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = ProfileController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class ProfileControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private ProfileService svc;

    @Nested
    class GetMyProfile {

        @Test
        void returns200() throws Exception {
            when(svc.getMyProfile()).thenReturn(ProfileDto.builder().username("staff01").build());

            mockMvc.perform(get("/api/profile/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("staff01"));
        }
    }

    @Nested
    class UpdateMyProfile {

        @Test
        void whenEmailBlank_returns400() throws Exception {
            UpdateProfileRequest req = new UpdateProfileRequest();
            req.setEmail(""); // @NotBlank

            mockMvc.perform(put("/api/profile/me")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).updateMyProfile(any());
        }

        @Test
        void whenEmailInvalidFormat_returns400() throws Exception {
            UpdateProfileRequest req = new UpdateProfileRequest();
            req.setEmail("not-an-email"); // @Email

            mockMvc.perform(put("/api/profile/me")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns200() throws Exception {
            UpdateProfileRequest req = new UpdateProfileRequest();
            req.setEmail("new@company.com");
            when(svc.updateMyProfile(any())).thenReturn(ProfileDto.builder().email("new@company.com").build());

            mockMvc.perform(put("/api/profile/me")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class ChangePassword {

        @Test
        void whenNewPasswordTooShort_returns400() throws Exception {
            ChangePasswordRequest req = new ChangePasswordRequest();
            req.setCurrentPassword("current123");
            req.setNewPassword("abc"); // @Size(min=6)

            mockMvc.perform(post("/api/profile/change-password")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).changePassword(any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            ChangePasswordRequest req = new ChangePasswordRequest();
            req.setCurrentPassword("current123");
            req.setNewPassword("newpass123");

            mockMvc.perform(post("/api/profile/change-password")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).changePassword(any(ChangePasswordRequest.class));
        }
    }
}
