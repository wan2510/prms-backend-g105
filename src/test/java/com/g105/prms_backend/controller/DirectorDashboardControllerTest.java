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
import com.g105.prms_backend.model.dto.dashboard.DirectorDashboardDto;
import com.g105.prms_backend.service.DirectorDashboardService;

/** Slice test cho {@link DirectorDashboardController}. Logic đã phủ ở DirectorDashboardServiceTest. */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = DirectorDashboardController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class DirectorDashboardControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private DirectorDashboardService svc;

    @Test
    void getDashboard_returns200WithBody() throws Exception {
        when(svc.getDashboard()).thenReturn(
            DirectorDashboardDto.builder().projectsCount(20).escalationsCount(3).build());

        mockMvc.perform(get("/api/director/dashboard"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.projectsCount").value(20))
            .andExpect(jsonPath("$.escalationsCount").value(3));
    }
}
