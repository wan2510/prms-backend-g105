package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.g105.prms_backend.model.dto.task.ReviewTaskRequest;
import com.g105.prms_backend.service.TaskWorkflowService;

/**
 * Slice test cho {@link TaskWorkflowController} — chỉ routing, status code.
 * Logic đã phủ ở TaskWorkflowServiceTest. Các DTO ở đây (ReviewTaskRequest)
 * chỉ có field String nên ObjectMapper() trần đủ dùng, không cần JavaTimeModule.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = TaskWorkflowController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class TaskWorkflowControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private TaskWorkflowService svc;

    @Nested
    class StaffEndpoints {

        @Test
        void myTasks_returns200() throws Exception {
            when(svc.listMyTasks()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/staff/my-tasks"))
                .andExpect(status().isOk());
        }

        @Test
        void accept_returns200() throws Exception {
            mockMvc.perform(post("/api/staff/tasks/{id}/accept", 1L))
                .andExpect(status().isOk());

            verify(svc).acceptTask(1L);
        }

        @Test
        void confirm_returns200() throws Exception {
            mockMvc.perform(post("/api/staff/tasks/{id}/confirm", 1L))
                .andExpect(status().isOk());

            verify(svc).confirmDone(1L);
        }
    }

    @Nested
    class ReviewerEndpoints {

        @Test
        void tasksOfStaff_returns200() throws Exception {
            when(svc.listByStaff(anyInt())).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/rm/staff/{staffId}/tasks", 5))
                .andExpect(status().isOk());

            verify(svc).listByStaff(5);
        }
    }

    @Nested
    class PmEndpoints {

        @Test
        void tasksForReview_passesStatusParam() throws Exception {
            when(svc.listForReview("SUBMITTED")).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/timesheet-tasks").param("status", "SUBMITTED"))
                .andExpect(status().isOk());

            verify(svc).listForReview("SUBMITTED");
        }

        @Test
        void tasksForReview_withoutStatusParam_returns200() throws Exception {
            when(svc.listForReview(null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/timesheet-tasks"))
                .andExpect(status().isOk());
        }

        @Test
        void review_returns200() throws Exception {
            ReviewTaskRequest req = new ReviewTaskRequest();
            req.setDecision("APPROVE");

            mockMvc.perform(post("/api/pm/tasks/{id}/review", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).review(eq(1L), any(ReviewTaskRequest.class));
        }
    }
}
