package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import com.g105.prms_backend.model.dto.allocationrequest.AllocationRequestDto;
import com.g105.prms_backend.model.dto.allocationrequest.ConfirmAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.CreateAllocationRequestReq;
import com.g105.prms_backend.model.dto.allocationrequest.UpdateAllocationRequestReq;
import com.g105.prms_backend.service.AllocationRequestService;

/**
 * Slice test cho {@link AllocationRequestController} — chỉ routing, status
 * code, validate DTO. Logic nghiệp vụ đã phủ ở AllocationRequestServiceTest.
 *
 * <p>Cùng cấu hình đã thống nhất cho mọi @WebMvcTest trong project (xem
 * ConflictControllerTest để biết lý do): excludeFilters loại JwtFilter,
 * ObjectMapper tự tạo thay vì @Autowired, addFilters=false, không kiểm tra
 * 401/403 ở tầng này.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = AllocationRequestController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class AllocationRequestControllerTest {

    @Autowired private MockMvc mockMvc;
    // Đăng ký JavaTimeModule: CreateAllocationRequestReq/UpdateAllocationRequestReq
    // có field LocalDate (startDate/endDate) — khác ConflictController chỉ có
    // String nên ObjectMapper() trần đủ dùng. Ở đây thiếu module này Jackson ném
    // InvalidDefinitionException khi serialize LocalDate.
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private AllocationRequestService svc;

    private CreateAllocationRequestReq validCreateReq() {
        CreateAllocationRequestReq req = new CreateAllocationRequestReq();
        req.setProjectId(1L);
        req.setEffortPercent(new BigDecimal("50"));
        req.setStartDate(LocalDate.of(2026, 2, 1));
        req.setEndDate(LocalDate.of(2026, 3, 1));
        return req;
    }

    @Nested
    class PmEndpoints {

        @Test
        void create_whenProjectIdMissing_returns400() throws Exception {
            CreateAllocationRequestReq req = validCreateReq();
            req.setProjectId(null); // @NotNull

            mockMvc.perform(post("/api/pm/allocation-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).create(any());
        }

        @Test
        void create_whenEffortPercentMissing_returns400() throws Exception {
            CreateAllocationRequestReq req = validCreateReq();
            req.setEffortPercent(null); // @NotNull

            mockMvc.perform(post("/api/pm/allocation-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void create_whenValid_returns200WithBody() throws Exception {
            AllocationRequestDto dto = AllocationRequestDto.builder().id(1L).status("SUBMITTED").build();
            when(svc.create(any())).thenReturn(dto);

            mockMvc.perform(post("/api/pm/allocation-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
        }

        @Test
        void listMine_returns200() throws Exception {
            when(svc.listMine()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/allocation-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        }

        @Test
        void teamLeadOptions_returns200() throws Exception {
            when(svc.teamLeadOptions()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/allocation-requests/team-leads"))
                .andExpect(status().isOk());
        }

        @Test
        void update_whenStartDateMissing_returns400() throws Exception {
            UpdateAllocationRequestReq req = new UpdateAllocationRequestReq();
            req.setEffortPercent(new BigDecimal("50"));
            req.setEndDate(LocalDate.of(2026, 3, 1));
            // startDate thiếu -> @NotNull

            mockMvc.perform(put("/api/pm/allocation-requests/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).update(anyLong(), any());
        }

        @Test
        void update_whenValid_returns200() throws Exception {
            UpdateAllocationRequestReq req = new UpdateAllocationRequestReq();
            req.setEffortPercent(new BigDecimal("50"));
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 3, 1));

            mockMvc.perform(put("/api/pm/allocation-requests/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).update(eq(1L), any(UpdateAllocationRequestReq.class));
        }

        @Test
        void cancel_returns200() throws Exception {
            mockMvc.perform(post("/api/pm/allocation-requests/{id}/cancel", 1L))
                .andExpect(status().isOk());

            verify(svc).cancel(1L);
        }

        @Test
        void approve_returns200() throws Exception {
            mockMvc.perform(post("/api/pm/allocation-requests/{id}/approve", 1L))
                .andExpect(status().isOk());

            verify(svc).approve(1L);
        }

        @Test
        void reject_withoutBody_returns200() throws Exception {
            // RejectAllocationReq required=false -> body có thể thiếu hẳn.
            mockMvc.perform(post("/api/pm/allocation-requests/{id}/reject", 1L))
                .andExpect(status().isOk());

            verify(svc).reject(eq(1L), eq(null));
        }

        @Test
        void candidateWorkloadForPm_returns200WithArray() throws Exception {
            when(svc.candidateWorkloadForPm(1L)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/pm/allocation-requests/{id}/candidates", 1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        }
    }

    @Nested
    class TlEndpoints {

        @Test
        void listForTl_passesStatusParam() throws Exception {
            when(svc.listForTl("SUBMITTED")).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/tl/allocation-requests").param("status", "SUBMITTED"))
                .andExpect(status().isOk());

            verify(svc).listForTl("SUBMITTED");
        }

        @Test
        void candidatesForTl_returns200() throws Exception {
            when(svc.candidatesForTl(1L)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/tl/allocation-requests/{id}/candidates", 1L))
                .andExpect(status().isOk());
        }

        @Test
        void confirm_whenCandidateStaffIdMissing_returns400() throws Exception {
            ConfirmAllocationReq req = new ConfirmAllocationReq(); // candidateStaffId null -> @NotNull

            mockMvc.perform(post("/api/tl/allocation-requests/{id}/confirm", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).confirm(anyLong(), any());
        }

        @Test
        void confirm_whenValid_returns200() throws Exception {
            ConfirmAllocationReq req = new ConfirmAllocationReq();
            req.setCandidateStaffId(10);

            mockMvc.perform(post("/api/tl/allocation-requests/{id}/confirm", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).confirm(eq(1L), any(ConfirmAllocationReq.class));
        }

        @Test
        void changeCandidate_whenCandidateStaffIdMissing_returns400() throws Exception {
            ConfirmAllocationReq req = new ConfirmAllocationReq();

            mockMvc.perform(put("/api/tl/allocation-requests/{id}/candidate", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void raiseConflict_returns200() throws Exception {
            mockMvc.perform(post("/api/tl/allocation-requests/{id}/raise-conflict", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"note\":\"Không đủ người\"}"))
                .andExpect(status().isOk());

            verify(svc).raiseConflict(eq(1L), any());
        }
    }
}
