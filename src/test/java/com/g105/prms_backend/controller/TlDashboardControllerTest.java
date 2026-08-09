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
import com.g105.prms_backend.model.dto.dashboard.TlDashboardDto;
import com.g105.prms_backend.service.TlDashboardService;

/** Slice test cho {@link TlDashboardController}. Logic đã phủ ở TlDashboardServiceTest. */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = TlDashboardController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class TlDashboardControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private TlDashboardService svc;

    @Test
    void getDashboard_returns200WithBody() throws Exception {
        when(svc.getDashboard()).thenReturn(
            TlDashboardDto.builder().teamMemberCount(5).pendingEvaluationCount(2).build());

        mockMvc.perform(get("/api/tl/dashboard"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.teamMemberCount").value(5))
            .andExpect(jsonPath("$.pendingEvaluationCount").value(2));
    }
}
