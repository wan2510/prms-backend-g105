package com.g105.prms_backend.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.g105.prms_backend.model.dto.hr.HrDashboardDto;
import com.g105.prms_backend.service.HrDashboardService;

/** Slice test cho {@link HrDashboardController}. Logic đã phủ ở HrDashboardServiceTest. */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = HrDashboardController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class HrDashboardControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private HrDashboardService svc;

    @Test
    void dashboard_returns200WithBody() throws Exception {
        when(svc.getDashboard()).thenReturn(
            HrDashboardDto.builder().totalStaff(100).activeStaff(90).build());

        mockMvc.perform(get("/api/hr/dashboard"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalStaff").value(100))
            .andExpect(jsonPath("$.activeStaff").value(90));
    }
}
