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
import com.g105.prms_backend.model.dto.dashboard.PmDashboardDto;
import com.g105.prms_backend.service.PmDashboardService;

/** Slice test cho {@link PmDashboardController}. Logic đã phủ ở PmDashboardServiceTest. */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = PmDashboardController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class PmDashboardControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private PmDashboardService svc;

    @Test
    void getDashboard_returns200WithBody() throws Exception {
        when(svc.getDashboard()).thenReturn(
            PmDashboardDto.builder().managedProjectsCount(3).teamMemberCount(10).build());

        mockMvc.perform(get("/api/pm/dashboard"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.managedProjectsCount").value(3))
            .andExpect(jsonPath("$.teamMemberCount").value(10));
    }
}
