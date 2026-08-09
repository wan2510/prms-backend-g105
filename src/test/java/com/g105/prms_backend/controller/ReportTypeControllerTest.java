package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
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
import com.g105.prms_backend.model.dto.admin.DictionaryItemDto;
import com.g105.prms_backend.model.dto.admin.DictionaryRequest;
import com.g105.prms_backend.service.DictionaryService;

/** Slice test cho {@link ReportTypeController}. Logic đã phủ ở DictionaryServiceTest. */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = ReportTypeController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class ReportTypeControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @MockitoBean private DictionaryService svc;

    private DictionaryRequest validReq() {
        DictionaryRequest req = new DictionaryRequest();
        req.setCode("MONTHLY");
        req.setName("Monthly Report");
        return req;
    }

    @Test
    void getAll_returns200() throws Exception {
        when(svc.getReportTypes()).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/admin/report-types"))
            .andExpect(status().isOk());
    }

    @Nested
    class Create {

        @Test
        void whenCodeBlank_returns400() throws Exception {
            DictionaryRequest req = validReq();
            req.setCode("");

            mockMvc.perform(post("/api/admin/report-types")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).createReportType(any());
        }

        @Test
        void whenValid_returns201() throws Exception {
            when(svc.createReportType(any())).thenReturn(DictionaryItemDto.builder().id(1).build());

            mockMvc.perform(post("/api/admin/report-types")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class UpdateAndToggle {

        @Test
        void update_returns200() throws Exception {
            when(svc.updateReportType(any(), any())).thenReturn(DictionaryItemDto.builder().id(1).build());

            mockMvc.perform(put("/api/admin/report-types/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isOk());
        }

        @Test
        void toggle_returns200() throws Exception {
            mockMvc.perform(patch("/api/admin/report-types/{id}/toggle", 1))
                .andExpect(status().isOk());

            verify(svc).toggleReportType(1);
        }
    }
}
