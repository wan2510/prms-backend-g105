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

/**
 * Slice test cho {@link ProjectTypeController} — cùng pattern
 * SkillsetControllerTest (đều là CRUD danh mục dùng chung qua
 * DictionaryService, chỉ khác method đích).
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = ProjectTypeController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class ProjectTypeControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private DictionaryService svc;

    private DictionaryRequest validReq() {
        DictionaryRequest req = new DictionaryRequest();
        req.setCode("FIXED_PRICE");
        req.setName("Fixed Price");
        return req;
    }

    @Nested
    class GetAll {

        @Test
        void returns200WithArray() throws Exception {
            when(svc.getProjectTypes()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/admin/project-types"))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Create {

        @Test
        void whenCodeBlank_returns400() throws Exception {
            DictionaryRequest req = validReq();
            req.setCode("");

            mockMvc.perform(post("/api/admin/project-types")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).createProjectType(any());
        }

        @Test
        void whenValid_returns201() throws Exception {
            when(svc.createProjectType(any())).thenReturn(
                DictionaryItemDto.builder().id(1).code("FIXED_PRICE").build());

            mockMvc.perform(post("/api/admin/project-types")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class Update {

        @Test
        void whenNameBlank_returns400() throws Exception {
            DictionaryRequest req = validReq();
            req.setName("");

            mockMvc.perform(put("/api/admin/project-types/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).updateProjectType(anyInt(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            when(svc.updateProjectType(any(), any())).thenReturn(
                DictionaryItemDto.builder().id(1).code("FIXED_PRICE").build());

            mockMvc.perform(put("/api/admin/project-types/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Toggle {

        @Test
        void returns200() throws Exception {
            mockMvc.perform(patch("/api/admin/project-types/{id}/toggle", 1))
                .andExpect(status().isOk());

            verify(svc).toggleProjectType(1);
        }
    }
}
