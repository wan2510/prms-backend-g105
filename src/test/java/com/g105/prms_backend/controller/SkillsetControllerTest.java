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
 * Slice test cho {@link SkillsetController} — chỉ phần định tuyến/validate
 * riêng của controller này. {@link DictionaryService} dùng chung cho nhiều
 * loại danh mục (Job Position, Job Level, Skillset, Project Type, Report
 * Type) — bản thân service đó cần bộ test riêng ở module Dictionary/Admin,
 * không lặp lại ở đây.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = SkillsetController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class SkillsetControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private DictionaryService svc;

    private DictionaryRequest validReq() {
        DictionaryRequest req = new DictionaryRequest();
        req.setCode("JAVA");
        req.setName("Java");
        return req;
    }

    @Nested
    class GetAll {

        @Test
        void returns200WithArray() throws Exception {
            when(svc.getSkillsets()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/dictionaries/skillsets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        }
    }

    @Nested
    class Create {

        @Test
        void whenCodeBlank_returns400() throws Exception {
            DictionaryRequest req = validReq();
            req.setCode(""); // @NotBlank

            mockMvc.perform(post("/api/dictionaries/skillsets")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).createSkillset(any());
        }

        @Test
        void whenNameTooLong_returns400() throws Exception {
            DictionaryRequest req = validReq();
            req.setName("a".repeat(151)); // @Size(max=150)

            mockMvc.perform(post("/api/dictionaries/skillsets")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns201() throws Exception {
            when(svc.createSkillset(any())).thenReturn(
                DictionaryItemDto.builder().id(1).code("JAVA").name("Java").build());

            mockMvc.perform(post("/api/dictionaries/skillsets")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class Update {

        @Test
        void whenCodeTooLong_returns400() throws Exception {
            DictionaryRequest req = validReq();
            req.setCode("a".repeat(51)); // @Size(max=50)

            mockMvc.perform(put("/api/dictionaries/skillsets/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).updateSkillset(anyInt(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            when(svc.updateSkillset(any(), any())).thenReturn(
                DictionaryItemDto.builder().id(1).code("JAVA").name("Java 21").build());

            mockMvc.perform(put("/api/dictionaries/skillsets/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Toggle {

        @Test
        void returns200() throws Exception {
            mockMvc.perform(patch("/api/dictionaries/skillsets/{id}/toggle", 1))
                .andExpect(status().isOk());

            verify(svc).toggleSkillset(1);
        }
    }
}
