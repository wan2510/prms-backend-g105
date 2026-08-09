package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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

/** Slice test cho {@link JobPositionController}. Logic đã phủ ở DictionaryServiceTest. */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = JobPositionController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class JobPositionControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @MockitoBean private DictionaryService svc;

    private DictionaryRequest validReq() {
        DictionaryRequest req = new DictionaryRequest();
        req.setCode("DEV");
        req.setName("Developer");
        return req;
    }

    @Test
    void getAll_returns200() throws Exception {
        when(svc.getJobPositions()).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/dictionaries/job-positions"))
            .andExpect(status().isOk());
    }

    @Nested
    class Create {

        @Test
        void whenCodeTooLong_returns400() throws Exception {
            DictionaryRequest req = validReq();
            req.setCode("a".repeat(51)); // @Size(max=50)

            mockMvc.perform(post("/api/dictionaries/job-positions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).createJobPosition(any());
        }

        @Test
        void whenValid_returns201() throws Exception {
            when(svc.createJobPosition(any())).thenReturn(
                DictionaryItemDto.builder().id(1).code("DEV").build());

            mockMvc.perform(post("/api/dictionaries/job-positions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class UpdateAndToggle {

        @Test
        void update_returns200() throws Exception {
            when(svc.updateJobPosition(any(), any())).thenReturn(
                DictionaryItemDto.builder().id(1).build());

            mockMvc.perform(put("/api/dictionaries/job-positions/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isOk());
        }

        @Test
        void toggle_returns200() throws Exception {
            mockMvc.perform(patch("/api/dictionaries/job-positions/{id}/toggle", 1))
                .andExpect(status().isOk());

            verify(svc).toggleJobPosition(1);
        }
    }
}
