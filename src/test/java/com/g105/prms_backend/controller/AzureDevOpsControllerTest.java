package com.g105.prms_backend.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.g105.prms_backend.model.dto.azure.AzureProjectDto;
import com.g105.prms_backend.model.dto.azure.AzureWorkItemDto;
import com.g105.prms_backend.model.dto.azure.AzureWorkItemRequest;
import com.g105.prms_backend.service.AzureDevOpsClient;

/**
 * Slice test cho {@link AzureDevOpsController} — chỉ routing/status. Không
 * có {@code @Valid} trên {@link AzureWorkItemRequest} nên không có case
 * validate 400. Logic thật của AzureDevOpsClient (gọi API Azure DevOps) test
 * riêng ở AzureDevOpsClientTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = AzureDevOpsController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class AzureDevOpsControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private AzureDevOpsClient azure;

    @Test
    void status_returns200WithConfiguredFlag() throws Exception {
        when(azure.isConfigured()).thenReturn(true);

        mockMvc.perform(get("/api/pm/azure/status"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.configured").value(true));
    }

    @Test
    void projects_returns200WithArray() throws Exception {
        when(azure.listProjects()).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/pm/azure/projects"))
            .andExpect(status().isOk());
    }

    @Test
    void workItems_returns200WithArray() throws Exception {
        when(azure.listWorkItems("MyProject")).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/pm/azure/projects/{project}/work-items", "MyProject"))
            .andExpect(status().isOk());
    }

    @Nested
    class CreateWorkItem {

        @Test
        void returns200WithBody() throws Exception {
            AzureWorkItemRequest req = new AzureWorkItemRequest();
            req.setWorkItemType("Task");
            req.setTitle("Task mới");
            req.setDescription("Mô tả");
            when(azure.createWorkItem("MyProject", "Task", "Task mới", "Mô tả"))
                .thenReturn(AzureWorkItemDto.builder().id(1L).title("Task mới").build());

            mockMvc.perform(post("/api/pm/azure/projects/{project}/work-items", "MyProject")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
        }
    }

    @Nested
    class UpdateWorkItem {

        @Test
        void returns200WithBody() throws Exception {
            AzureWorkItemRequest req = new AzureWorkItemRequest();
            req.setTitle("Tên mới");
            req.setState("Doing");
            when(azure.updateWorkItem(999L, "Tên mới", "Doing"))
                .thenReturn(AzureWorkItemDto.builder().id(999L).title("Tên mới").build());

            mockMvc.perform(patch("/api/pm/azure/work-items/{id}", 999L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
        }
    }
}
