package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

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
import com.g105.prms_backend.model.dto.assignment.SubstituteAssignmentRequest;
import com.g105.prms_backend.model.dto.assignment.UpdateAssignmentRequest;
import com.g105.prms_backend.service.AssignmentService;

/**
 * Slice test cho {@link AssignmentController} — chỉ routing/status/validate.
 * Logic đã phủ ở AssignmentServiceTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = AssignmentController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class AssignmentControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private AssignmentService svc;

    @Nested
    class UpdateAssignment {

        @Test
        void whenBodyEmpty_stillReturns200() throws Exception {
            // Không có annotation validate nào trên UpdateAssignmentRequest -> body
            // rỗng (mọi field null) vẫn hợp lệ theo đúng ngữ nghĩa PATCH.
            mockMvc.perform(patch("/api/assignments/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}"))
                .andExpect(status().isOk());

            verify(svc).updateAssignment(eq(1L), any(UpdateAssignmentRequest.class));
        }

        @Test
        void whenValid_returns200() throws Exception {
            UpdateAssignmentRequest req = new UpdateAssignmentRequest();
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 6, 30));
            req.setAllocationPercent(new BigDecimal("80"));

            mockMvc.perform(patch("/api/assignments/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).updateAssignment(eq(1L), any(UpdateAssignmentRequest.class));
        }
    }

    @Nested
    class SubstituteAssignment {

        @Test
        void whenNewStaffIdMissing_returns400() throws Exception {
            SubstituteAssignmentRequest req = new SubstituteAssignmentRequest();
            req.setReason("Lý do nào đó"); // newStaffId thiếu -> @NotNull

            mockMvc.perform(post("/api/assignments/{id}/substitute", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).substituteAssignment(any(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            SubstituteAssignmentRequest req = new SubstituteAssignmentRequest();
            req.setNewStaffId(10);

            mockMvc.perform(post("/api/assignments/{id}/substitute", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).substituteAssignment(eq(1L), any(SubstituteAssignmentRequest.class));
        }
    }
}
