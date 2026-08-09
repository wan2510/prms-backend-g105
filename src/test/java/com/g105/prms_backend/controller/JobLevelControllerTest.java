package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

/**
 * Slice test cho {@link JobLevelController}. Khác các controller danh mục
 * khác: dùng DELETE (không phải PATCH .../toggle), khớp đúng bản chất một
 * chiều của deleteJobLevel() ở service. Logic đã phủ ở DictionaryServiceTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = JobLevelController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class JobLevelControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @MockitoBean private DictionaryService svc;

    private DictionaryRequest validReq() {
        DictionaryRequest req = new DictionaryRequest();
        req.setCode("JR");
        req.setName("Junior");
        req.setSortOrder(1);
        return req;
    }

    @Test
    void getAll_returns200() throws Exception {
        when(svc.getJobLevels()).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/dictionaries/job-levels"))
            .andExpect(status().isOk());
    }

    @Nested
    class Create {

        @Test
        void whenNameBlank_returns400() throws Exception {
            DictionaryRequest req = validReq();
            req.setName(""); // @NotBlank

            mockMvc.perform(post("/api/dictionaries/job-levels")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).createJobLevel(any());
        }

        @Test
        void whenValid_returns201() throws Exception {
            when(svc.createJobLevel(any())).thenReturn(DictionaryItemDto.builder().id(1).build());

            mockMvc.perform(post("/api/dictionaries/job-levels")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class UpdateAndDelete {

        @Test
        void update_returns200() throws Exception {
            when(svc.updateJobLevel(any(), any())).thenReturn(DictionaryItemDto.builder().id(1).build());

            mockMvc.perform(put("/api/dictionaries/job-levels/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isOk());
        }

        @Test
        void delete_returns204NoContent() throws Exception {
            mockMvc.perform(delete("/api/dictionaries/job-levels/{id}", 1))
                .andExpect(status().isNoContent());

            verify(svc).deleteJobLevel(1);
        }
    }
}
