package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.project.CreateProjectRequest;
import com.g105.prms_backend.model.dto.project.ProjectDto;
import com.g105.prms_backend.model.dto.project.UpdateProjectRequest;
import com.g105.prms_backend.service.ProjectService;

/**
 * Slice test cho {@link ProjectController} — chỉ routing, status code,
 * validate DTO. Logic đã phủ ở ProjectServiceTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = ProjectController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class ProjectControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private ProjectService svc;

    private CreateProjectRequest validCreateReq() {
        CreateProjectRequest req = new CreateProjectRequest();
        req.setProjectName("Dự án mới");
        req.setStartDate(LocalDate.of(2026, 2, 1));
        req.setEndDate(LocalDate.of(2026, 12, 31));
        req.setCreateAzureProject(false);
        return req;
    }

    @Nested
    class ListAndGet {

        @Test
        void list_returns200WithArray() throws Exception {
            when(svc.listMine()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/projects"))
                .andExpect(status().isOk());
        }

        @Test
        void get_returns200() throws Exception {
            when(svc.get(100L)).thenReturn(ProjectDto.builder().projectId(100L).build());

            mockMvc.perform(get("/api/pm/projects/{id}", 100L))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Create {

        @Test
        void whenProjectNameBlank_returns400() throws Exception {
            CreateProjectRequest req = validCreateReq();
            req.setProjectName(""); // @NotBlank

            mockMvc.perform(post("/api/pm/projects")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).create(any());
        }

        @Test
        void whenProjectNameTooLong_returns400() throws Exception {
            CreateProjectRequest req = validCreateReq();
            req.setProjectName("a".repeat(251)); // @Size(max=250)

            mockMvc.perform(post("/api/pm/projects")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns201() throws Exception {
            ProjectDto dto = ProjectDto.builder().projectId(1L).status("ACTIVE").build();
            when(svc.create(any())).thenReturn(dto);

            mockMvc.perform(post("/api/pm/projects")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class Update {

        @Test
        void whenAzureIdTooLong_returns400() throws Exception {
            UpdateProjectRequest req = new UpdateProjectRequest();
            req.setAzureDevopsProjectId("a".repeat(201)); // @Size(max=200)

            mockMvc.perform(put("/api/pm/projects/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).update(anyLong(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            when(svc.update(eq(1L), any())).thenReturn(ProjectDto.builder().projectId(1L).build());

            UpdateProjectRequest req = new UpdateProjectRequest();
            req.setStatus("FULFILLED");

            mockMvc.perform(put("/api/pm/projects/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Delete {

        @Test
        void returns204NoContent() throws Exception {
            mockMvc.perform(delete("/api/pm/projects/{id}", 1L))
                .andExpect(status().isNoContent());

            verify(svc).delete(1L);
        }
    }
}
