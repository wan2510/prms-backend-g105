package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
import com.g105.prms_backend.model.dto.planning.CreateMilestoneRequest;
import com.g105.prms_backend.model.dto.planning.CreateScopeItemRequest;
import com.g105.prms_backend.model.dto.planning.MilestoneDto;
import com.g105.prms_backend.model.dto.planning.ScopeItemDto;
import com.g105.prms_backend.model.dto.planning.UpdateMilestoneRequest;
import com.g105.prms_backend.model.dto.planning.UpdateScopeItemRequest;
import com.g105.prms_backend.service.PlanningService;

/**
 * Slice test cho {@link PlanningController} — chỉ routing/status/validate.
 * Logic đã phủ ở PlanningServiceTest. Không có Authentication thô.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = PlanningController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class PlanningControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private PlanningService svc;

    private CreateMilestoneRequest validMilestoneReq() {
        CreateMilestoneRequest req = new CreateMilestoneRequest();
        req.setProjectId(100L);
        req.setName("Milestone 1");
        req.setStartDate(LocalDate.of(2026, 2, 1));
        req.setEndDate(LocalDate.of(2026, 3, 1));
        return req;
    }

    private CreateScopeItemRequest validScopeReq() {
        CreateScopeItemRequest req = new CreateScopeItemRequest();
        req.setProjectId(100L);
        req.setDescription("Item A");
        req.setInScope(true);
        return req;
    }

    @Nested
    class Milestones {

        @Test
        void list_whenProjectIdMissing_returns500DueToMissingExceptionHandler() throws Exception {
            // Cùng lỗi hệ thống đã phát hiện ở Allocation/Task/StaffManagement:
            // @RequestParam Long projectId bắt buộc nhưng thiếu -> catch-all 500.
            mockMvc.perform(get("/api/pm/planning/milestones"))
                .andExpect(status().isInternalServerError());
        }

        @Test
        void list_whenProjectIdPresent_returns200() throws Exception {
            when(svc.listMilestones(100L)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/planning/milestones").param("projectId", "100"))
                .andExpect(status().isOk());
        }

        @Test
        void create_whenNameBlank_returns400() throws Exception {
            CreateMilestoneRequest req = validMilestoneReq();
            req.setName(""); // @NotBlank

            mockMvc.perform(post("/api/pm/planning/milestones")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).createMilestone(any());
        }

        @Test
        void create_whenValid_returns201() throws Exception {
            when(svc.createMilestone(any())).thenReturn(
                MilestoneDto.builder().milestoneId(1L).status("PENDING").build());

            mockMvc.perform(post("/api/pm/planning/milestones")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validMilestoneReq())))
                .andExpect(status().isCreated());
        }

        @Test
        void update_returns200() throws Exception {
            UpdateMilestoneRequest req = new UpdateMilestoneRequest();
            req.setName("Tên mới");
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 3, 1));
            when(svc.updateMilestone(eq(1L), any())).thenReturn(
                MilestoneDto.builder().milestoneId(1L).name("Tên mới").build());

            mockMvc.perform(put("/api/pm/planning/milestones/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).updateMilestone(eq(1L), any(UpdateMilestoneRequest.class));
        }
    }

    @Nested
    class ScopeItems {

        @Test
        void list_whenProjectIdMissing_returns500DueToMissingExceptionHandler() throws Exception {
            mockMvc.perform(get("/api/pm/planning/scope-items"))
                .andExpect(status().isInternalServerError());
        }

        @Test
        void list_whenProjectIdPresent_returns200() throws Exception {
            when(svc.listScopeItems(100L)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/planning/scope-items").param("projectId", "100"))
                .andExpect(status().isOk());
        }

        @Test
        void create_whenInScopeMissing_returns400() throws Exception {
            CreateScopeItemRequest req = validScopeReq();
            req.setInScope(null); // @NotNull

            mockMvc.perform(post("/api/pm/planning/scope-items")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).createScopeItem(any());
        }

        @Test
        void create_whenDescriptionBlank_returns400() throws Exception {
            CreateScopeItemRequest req = validScopeReq();
            req.setDescription(""); // @NotBlank

            mockMvc.perform(post("/api/pm/planning/scope-items")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void create_whenValid_returns201() throws Exception {
            when(svc.createScopeItem(any())).thenReturn(
                ScopeItemDto.builder().scopeId(1L).inScope(true).build());

            mockMvc.perform(post("/api/pm/planning/scope-items")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validScopeReq())))
                .andExpect(status().isCreated());
        }

        @Test
        void update_returns200() throws Exception {
            UpdateScopeItemRequest req = new UpdateScopeItemRequest();
            req.setDescription("Mới");
            req.setInScope(false);
            when(svc.updateScopeItem(eq(1L), any())).thenReturn(
                ScopeItemDto.builder().scopeId(1L).inScope(false).build());

            mockMvc.perform(put("/api/pm/planning/scope-items/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).updateScopeItem(eq(1L), any(UpdateScopeItemRequest.class));
        }
    }
}
