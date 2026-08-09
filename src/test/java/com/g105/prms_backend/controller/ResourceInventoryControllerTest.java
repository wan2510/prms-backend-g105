package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.g105.prms_backend.model.dto.resource.PaginatedResourceResponse;
import com.g105.prms_backend.model.dto.resource.ResourceDetailDto;
import com.g105.prms_backend.model.dto.resource.UpdateResourceRequest;
import com.g105.prms_backend.service.ResourceInventoryService;

/**
 * Slice test cho {@link ResourceInventoryController} — chỉ routing/status/
 * validate. Logic đã phủ ở ResourceInventoryServiceTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = ResourceInventoryController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class ResourceInventoryControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private ResourceInventoryService svc;

    @Nested
    class GetResources {

        @Test
        void whenNoParams_usesDefaultsPage1Size15() throws Exception {
            when(svc.getResources(null, null, null, null, 1, 15))
                .thenReturn(PaginatedResourceResponse.builder().content(Collections.emptyList()).build());

            mockMvc.perform(get("/api/resources"))
                .andExpect(status().isOk());

            verify(svc).getResources(null, null, null, null, 1, 15);
        }

        @Test
        void passesAllFilterParams() throws Exception {
            when(svc.getResources("nguyen", "available", "Java", "Team A", 2, 10))
                .thenReturn(PaginatedResourceResponse.builder().content(Collections.emptyList()).build());

            mockMvc.perform(get("/api/resources")
                    .param("search", "nguyen")
                    .param("status", "available")
                    .param("skill", "Java")
                    .param("department", "Team A")
                    .param("page", "2")
                    .param("size", "10"))
                .andExpect(status().isOk());

            verify(svc).getResources("nguyen", "available", "Java", "Team A", 2, 10);
        }
    }

    @Nested
    class GetResourceById {

        @Test
        void returns200() throws Exception {
            when(svc.getResourceDetail(1)).thenReturn(ResourceDetailDto.builder().id(1).build());

            mockMvc.perform(get("/api/resources/{id}", 1))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class UpdateResource {

        @Test
        void whenLevelBlank_returns400() throws Exception {
            UpdateResourceRequest req = new UpdateResourceRequest();
            req.setLevel(""); // @NotBlank

            mockMvc.perform(put("/api/resources/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).updateResource(any(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            UpdateResourceRequest req = new UpdateResourceRequest();
            req.setLevel("Senior");

            mockMvc.perform(put("/api/resources/{id}", 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).updateResource(org.mockito.ArgumentMatchers.eq(1), any(UpdateResourceRequest.class));
        }
    }

    @Nested
    class SkillsAndDepartments {

        @Test
        void getSkills_returns200WithArray() throws Exception {
            when(svc.getSkills()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/resources/skills"))
                .andExpect(status().isOk());
        }

        @Test
        void getDepartments_returns200WithArray() throws Exception {
            when(svc.getDepartments()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/resources/departments"))
                .andExpect(status().isOk());
        }
    }
}
