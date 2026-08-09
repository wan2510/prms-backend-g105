package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;
import java.util.Map;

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
import com.g105.prms_backend.model.dto.admin.SaveSystemConfigRequest;
import com.g105.prms_backend.model.dto.admin.SystemConfigDto;
import com.g105.prms_backend.model.dto.admin.TestConnectionRequest;
import com.g105.prms_backend.service.SystemConfigService;

/**
 * Slice test cho {@link SystemConfigController} — routing/status/validate.
 * Logic (đặc biệt việc PAT không bao giờ lộ plaintext) đã phủ ở
 * SystemConfigServiceTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = SystemConfigController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class SystemConfigControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private SystemConfigService svc;

    @Nested
    class GetAndSave {

        @Test
        void get_returns200() throws Exception {
            when(svc.get()).thenReturn(SystemConfigDto.builder().organization("Org").patMasked(null).build());

            mockMvc.perform(get("/api/admin/system-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organization").value("Org"));
        }

        @Test
        void save_whenOrganizationBlank_returns400() throws Exception {
            SaveSystemConfigRequest req = new SaveSystemConfigRequest();
            req.setOrganization(""); // @NotBlank

            mockMvc.perform(put("/api/admin/system-config")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).save(any());
        }

        @Test
        void save_whenSyncIntervalBelowMin_returns400() throws Exception {
            SaveSystemConfigRequest req = new SaveSystemConfigRequest();
            req.setOrganization("Org");
            req.setSyncIntervalMinutes(1); // @Min(5)

            mockMvc.perform(put("/api/admin/system-config")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void save_whenSyncIntervalAboveMax_returns400() throws Exception {
            SaveSystemConfigRequest req = new SaveSystemConfigRequest();
            req.setOrganization("Org");
            req.setSyncIntervalMinutes(1441); // @Max(1440)

            mockMvc.perform(put("/api/admin/system-config")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void save_whenValid_returns200() throws Exception {
            SaveSystemConfigRequest req = new SaveSystemConfigRequest();
            req.setOrganization("Org");
            when(svc.save(any())).thenReturn(SystemConfigDto.builder().organization("Org").build());

            mockMvc.perform(put("/api/admin/system-config")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class TestConnection {

        @Test
        void withoutBody_stillReaches200() throws Exception {
            // @RequestBody(required = false) -> test config hiện tại nếu body rỗng.
            when(svc.testConnection(isNull())).thenReturn(Map.of("success", true, "projectCount", 3));

            mockMvc.perform(post("/api/admin/system-config/test"))
                .andExpect(status().isOk());

            verify(svc).testConnection(isNull());
        }

        @Test
        void withBody_passesThrough() throws Exception {
            TestConnectionRequest req = new TestConnectionRequest();
            req.setOrganization("Org");
            req.setPat("pat-value");
            when(svc.testConnection(any())).thenReturn(Map.of("success", true, "projectCount", 1));

            mockMvc.perform(post("/api/admin/system-config/test")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).testConnection(any(TestConnectionRequest.class));
        }
    }

    @Nested
    class SyncEndpoints {

        @Test
        void sync_returns200() throws Exception {
            when(svc.manualSync()).thenReturn(SystemConfigDto.builder().lastSyncStatus("SUCCESS").build());

            mockMvc.perform(post("/api/admin/system-config/sync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastSyncStatus").value("SUCCESS"));
        }

        @Test
        void syncedItems_returns200WithArray() throws Exception {
            when(svc.syncedItems()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/admin/system-config/synced-items"))
                .andExpect(status().isOk());
        }

        @Test
        void projectMappings_returns200WithArray() throws Exception {
            when(svc.projectMappings()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/admin/system-config/project-mappings"))
                .andExpect(status().isOk());
        }
    }
}
