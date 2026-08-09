package com.g105.prms_backend.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.admin.AdminDashboardStatsDto;
import com.g105.prms_backend.service.AdminDashboardService;

/** Slice test cho {@link AdminDashboardController}. Logic đã phủ ở AdminDashboardServiceTest. */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = AdminDashboardController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class AdminDashboardControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private AdminDashboardService svc;

    @Nested
    class Stats {

        @Test
        void returns200WithBody() throws Exception {
            when(svc.getStats()).thenReturn(AdminDashboardStatsDto.builder().totalUsers(50).build());

            mockMvc.perform(get("/api/admin/dashboard/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(50));
        }
    }

    @Nested
    class AuditLogs {

        @Test
        void whenNoParams_usesDefaultsPage0Size20() throws Exception {
            when(svc.getRecentAuditLogs(0, 20)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/admin/audit-logs"))
                .andExpect(status().isOk());

            verify(svc).getRecentAuditLogs(0, 20);
        }

        @Test
        void passesPageAndSizeParams() throws Exception {
            when(svc.getRecentAuditLogs(2, 50)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/admin/audit-logs").param("page", "2").param("size", "50"))
                .andExpect(status().isOk());

            verify(svc).getRecentAuditLogs(2, 50);
        }
    }
}
