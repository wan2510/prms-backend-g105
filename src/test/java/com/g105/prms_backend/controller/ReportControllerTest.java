package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.report.CreateReportRequest;
import com.g105.prms_backend.model.dto.report.ReportDto;
import com.g105.prms_backend.model.dto.report.ReviewReportRequest;
import com.g105.prms_backend.service.ReportService;

/**
 * Slice test cho {@link ReportController}. Lưu ý: {@code create()} trả về
 * {@code ResponseEntity.ok(...)} tường minh (200), KHÔNG PHẢI 201 như thường
 * lệ cho POST tạo mới — controller khác trong project đa số dùng
 * {@code @ResponseStatus(CREATED)} hoặc trả trực tiếp DTO (Spring tự 200),
 * còn ở đây tác giả cố tình bọc ResponseEntity.ok() nên vẫn là 200.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = ReportController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class ReportControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private ReportService svc;

    private CreateReportRequest validReq() {
        CreateReportRequest req = new CreateReportRequest();
        req.setTypeCode("PROGRESS");
        req.setSummary("Tình hình tuần này");
        return req;
    }

    @Nested
    class ListAndDetail {

        @Test
        void list_returns200WithArray() throws Exception {
            when(svc.list(null, null, null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/reports"))
                .andExpect(status().isOk());
        }

        @Test
        void list_passesAllFilterParams() throws Exception {
            when(svc.list("SENT", "PROGRESS", 100L)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/reports")
                    .param("status", "SENT")
                    .param("type", "PROGRESS")
                    .param("projectId", "100"))
                .andExpect(status().isOk());

            verify(svc).list("SENT", "PROGRESS", 100L);
        }

        @Test
        void detail_returns200() throws Exception {
            when(svc.detail(1L)).thenReturn(ReportDto.builder().reportId(1L).build());

            mockMvc.perform(get("/api/reports/{id}", 1L))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Create {

        @Test
        void whenTypeCodeBlank_returns400() throws Exception {
            CreateReportRequest req = validReq();
            req.setTypeCode("");

            mockMvc.perform(post("/api/reports")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).create(any());
        }

        @Test
        void whenSummaryBlank_returns400() throws Exception {
            CreateReportRequest req = validReq();
            req.setSummary("");

            mockMvc.perform(post("/api/reports")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns200NotCreated() throws Exception {
            // Xem Javadoc class: create() bọc ResponseEntity.ok() tường minh -> 200.
            when(svc.create(any())).thenReturn(ReportDto.builder().reportId(1L).status("SENT").build());

            mockMvc.perform(post("/api/reports")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Update {

        @Test
        void whenSummaryBlank_returns400() throws Exception {
            CreateReportRequest req = validReq();
            req.setSummary("");

            mockMvc.perform(put("/api/reports/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).update(anyLong(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            when(svc.update(eq(1L), any())).thenReturn(ReportDto.builder().reportId(1L).build());

            mockMvc.perform(put("/api/reports/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Review {

        @Test
        void whenActionInvalid_returns400() throws Exception {
            ReviewReportRequest req = new ReviewReportRequest();
            req.setAction("MAYBE"); // @Pattern

            mockMvc.perform(patch("/api/reports/{id}/review", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).review(anyLong(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            ReviewReportRequest req = new ReviewReportRequest();
            req.setAction("APPROVE");
            when(svc.review(eq(1L), any())).thenReturn(ReportDto.builder().reportId(1L).status("RECEIVED").build());

            mockMvc.perform(patch("/api/reports/{id}/review", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
        }
    }
}
