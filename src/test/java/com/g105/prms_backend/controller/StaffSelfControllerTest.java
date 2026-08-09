package com.g105.prms_backend.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.g105.prms_backend.model.dto.dashboard.StaffDashboardDto;
import com.g105.prms_backend.service.StaffSelfService;

/**
 * Slice test cho {@link StaffSelfController} — chỉ routing/status code, không
 * kiểm tra hành vi {@code @PreAuthorize} (401/403) ở tầng slice test (xem ghi
 * chú chung ở ConflictControllerTest).
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = StaffSelfController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class StaffSelfControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private StaffSelfService svc;

    @Test
    void myAssignments_returns200WithArray() throws Exception {
        when(svc.getMyAssignments()).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/staff/my-assignments"))
            .andExpect(status().isOk());
    }

    @Test
    void mySchedule_returns200WithArray() throws Exception {
        when(svc.getMyUpcomingAssignments()).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/staff/my-schedule"))
            .andExpect(status().isOk());
    }

    @Test
    void dashboard_returns200() throws Exception {
        when(svc.getDashboard()).thenReturn(StaffDashboardDto.builder().build());

        mockMvc.perform(get("/api/staff/dashboard"))
            .andExpect(status().isOk());
    }
}
