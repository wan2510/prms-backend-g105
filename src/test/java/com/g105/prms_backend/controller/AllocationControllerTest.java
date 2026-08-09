package com.g105.prms_backend.controller;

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
import com.g105.prms_backend.model.dto.allocation.ProjectLookupDto;
import com.g105.prms_backend.service.AllocationService;

/**
 * Slice test cho {@link AllocationController} — chỉ routing, status code,
 * tham số query. Logic đã phủ ở AllocationServiceTest.
 *
 * <p>Class này có {@code @PreAuthorize} ở MỨC CLASS ("RESOURCE_MANAGER") thay
 * vì từng method — không ảnh hưởng gì tới slice test vì như các controller
 * khác, @WebMvcTest ở đây không thực thi @PreAuthorize (xem ghi chú ở
 * ConflictControllerTest); chỉ kiểm tra routing/tham số/status code.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = AllocationController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class AllocationControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AllocationService svc;

    @Nested
    class GetAllocations {

        @Test
        void getAllocations_returns200WithArray() throws Exception {
            when(svc.getAllocations(null, null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/allocations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        }

        @Test
        void getAllocations_passesProjectIdAndSearchParams() throws Exception {
            when(svc.getAllocations(10L, "nguyen")).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/allocations")
                    .param("projectId", "10")
                    .param("search", "nguyen"))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class GetTimeline {

        @Test
        void getTimeline_whenParamsMissing_returns500DueToMissingExceptionHandler() throws Exception {
            // PHÁT HIỆN: startDate/endDate là @RequestParam bắt buộc (không có
            // required=false), nên thiếu tham số đúng ra phải trả 400 theo mặc
            // định của Spring (MissingServletRequestParameterException). Nhưng
            // GlobalExceptionHandler chỉ có handler riêng cho AppException và
            // MethodArgumentNotValidException — không có handler cho
            // MissingServletRequestParameterException — nên nó rơi vào catch-all
            // @ExceptionHandler(Exception.class) và trả về 500 thay vì 400.
            // Đây là hành vi THỰC TẾ hiện tại, không phải hành vi đúng — nên báo
            // lại để cân nhắc thêm handler riêng cho MissingServletRequestParameterException.
            mockMvc.perform(get("/api/allocations/timeline"))
                .andExpect(status().isInternalServerError());
        }

        @Test
        void getTimeline_whenParamsPresent_returns200() throws Exception {
            when(svc.getTimeline("2026-01-01", "2026-12-31")).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/allocations/timeline")
                    .param("startDate", "2026-01-01")
                    .param("endDate", "2026-12-31"))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class GetProjects {

        @Test
        void getProjects_returns200WithArray() throws Exception {
            when(svc.getProjectLookup()).thenReturn(
                Collections.singletonList(new ProjectLookupDto(1L, "Dự án Alpha")));

            mockMvc.perform(get("/api/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Dự án Alpha"));
        }
    }
}
