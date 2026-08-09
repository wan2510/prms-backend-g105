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

import java.math.BigDecimal;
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
import com.g105.prms_backend.model.dto.task.CreateTaskRequest;
import com.g105.prms_backend.model.dto.task.TaskDto;
import com.g105.prms_backend.model.dto.task.UpdateTaskRequest;
import com.g105.prms_backend.service.TaskService;

/**
 * Slice test cho {@link TaskController} — chỉ routing, status code, validate
 * DTO. Logic đã phủ ở TaskServiceTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = TaskController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class TaskControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private TaskService svc;

    private CreateTaskRequest validCreateReq() {
        CreateTaskRequest req = new CreateTaskRequest();
        req.setProjectId(1L);
        req.setTitle("Task mới");
        req.setStartDate(LocalDate.of(2026, 2, 1));
        req.setDueDate(LocalDate.of(2026, 2, 10));
        req.setPlannedHours(new BigDecimal("40"));
        return req;
    }

    @Nested
    class List_ {

        @Test
        void list_returns200WithArray() throws Exception {
            when(svc.list(null, null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/tasks"))
                .andExpect(status().isOk());
        }

        @Test
        void list_passesProjectIdAndMilestoneIdParams() throws Exception {
            when(svc.list(10L, 20L)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/tasks").param("projectId", "10").param("milestoneId", "20"))
                .andExpect(status().isOk());

            verify(svc).list(10L, 20L);
        }

        @Test
        void listAssignableStaff_whenProjectIdMissing_returns500DueToMissingExceptionHandler() throws Exception {
            // Cùng lỗi hệ thống đã phát hiện ở AllocationControllerTest.getTimeline:
            // GlobalExceptionHandler chưa có @ExceptionHandler riêng cho
            // MissingServletRequestParameterException, nên rơi vào catch-all
            // Exception.class và trả 500 thay vì 400 mặc định của Spring.
            mockMvc.perform(get("/api/pm/tasks/assignable-staff"))
                .andExpect(status().isInternalServerError());
        }

        @Test
        void listAssignableStaff_whenProjectIdPresent_returns200() throws Exception {
            when(svc.listAssignableStaff(1L)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/tasks/assignable-staff").param("projectId", "1"))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Create {

        @Test
        void create_whenTitleBlank_returns400() throws Exception {
            CreateTaskRequest req = validCreateReq();
            req.setTitle(""); // @NotBlank

            mockMvc.perform(post("/api/pm/tasks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).create(any());
        }

        @Test
        void create_whenPlannedHoursZero_returns400() throws Exception {
            CreateTaskRequest req = validCreateReq();
            req.setPlannedHours(BigDecimal.ZERO); // @DecimalMin("0.01")

            mockMvc.perform(post("/api/pm/tasks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void create_whenPlannedHoursExceedsMax_returns400() throws Exception {
            CreateTaskRequest req = validCreateReq();
            req.setPlannedHours(new BigDecimal("10000")); // > @DecimalMax("9999.99")

            mockMvc.perform(post("/api/pm/tasks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void create_whenValid_returns201() throws Exception {
            TaskDto dto = TaskDto.builder().taskId(1L).status("PENDING").build();
            when(svc.create(any())).thenReturn(dto);

            mockMvc.perform(post("/api/pm/tasks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class Update {

        @Test
        void update_whenTitleTooLong_returns400() throws Exception {
            UpdateTaskRequest req = new UpdateTaskRequest();
            req.setTitle("a".repeat(301)); // @Size(max=300)

            mockMvc.perform(put("/api/pm/tasks/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).update(anyLong(), any());
        }

        @Test
        void update_whenValid_returns200() throws Exception {
            UpdateTaskRequest req = new UpdateTaskRequest();
            req.setTitle("Tiêu đề mới");

            mockMvc.perform(put("/api/pm/tasks/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).update(eq(1L), any(UpdateTaskRequest.class));
        }
    }

    @Nested
    class SyncAndImportAndDelete {

        @Test
        void sync_returns200() throws Exception {
            mockMvc.perform(post("/api/pm/tasks/{id}/sync", 1L))
                .andExpect(status().isOk());

            verify(svc).sync(1L);
        }

        @Test
        void importFromAzure_whenProjectIdMissing_returns500DueToMissingExceptionHandler() throws Exception {
            // Cùng nguyên nhân với listAssignableStaff ở trên.
            mockMvc.perform(post("/api/pm/tasks/import"))
                .andExpect(status().isInternalServerError());
        }

        @Test
        void importFromAzure_whenValid_returns200() throws Exception {
            when(svc.importFromAzure(1L)).thenReturn(Collections.emptyList());

            mockMvc.perform(post("/api/pm/tasks/import").param("projectId", "1"))
                .andExpect(status().isOk());
        }

        @Test
        void delete_returns204NoContent() throws Exception {
            mockMvc.perform(delete("/api/pm/tasks/{id}", 1L))
                .andExpect(status().isNoContent());

            verify(svc).delete(1L);
        }
    }
}
