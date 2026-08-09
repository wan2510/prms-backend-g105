package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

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
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.hr.HrStaffingReportDto;
import com.g105.prms_backend.service.HrReportService;

/**
 * Slice test cho {@link HrReportController}. Cả 2 endpoint đều có
 * {@code @RequestParam} bắt buộc -> cùng bug hệ thống đã phát hiện nhiều lần
 * (Allocation/Task/StaffManagement/Planning): thiếu param -> 500 thay vì 400.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = HrReportController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class HrReportControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private HrReportService svc;

    @Nested
    class Report {

        @Test
        void whenParamsMissing_returns500DueToMissingExceptionHandler() throws Exception {
            mockMvc.perform(get("/api/hr/reports"))
                .andExpect(status().isInternalServerError());
        }

        @Test
        void whenParamsPresent_returns200() throws Exception {
            when(svc.report(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)))
                .thenReturn(HrStaffingReportDto.builder().newHiresCount(3).build());

            mockMvc.perform(get("/api/hr/reports")
                    .param("from", "2026-01-01")
                    .param("to", "2026-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newHiresCount").value(3));
        }
    }

    @Nested
    class Export {

        @Test
        void whenParamsMissing_returns500DueToMissingExceptionHandler() throws Exception {
            mockMvc.perform(get("/api/hr/reports/export"))
                .andExpect(status().isInternalServerError());
        }

        @Test
        void whenParamsPresent_returnsXlsxWithAttachmentHeader() throws Exception {
            when(svc.exportXlsx(any(), any())).thenReturn("fake-xlsx".getBytes());

            mockMvc.perform(get("/api/hr/reports/export")
                    .param("from", "2026-01-01")
                    .param("to", "2026-01-31"))
                .andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers.header().string(
                    "Content-Disposition", org.hamcrest.Matchers.containsString("HR_Report_")));
        }
    }
}
