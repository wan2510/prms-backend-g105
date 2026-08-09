package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.leave.CreateLeaveRequestRequest;
import com.g105.prms_backend.model.dto.leave.LeaveDecisionRequest;
import com.g105.prms_backend.model.dto.leave.LeaveDecisionResponse;
import com.g105.prms_backend.model.dto.leave.LeaveRequestDto;
import com.g105.prms_backend.service.LeaveRequestService;

/**
 * Slice test cho {@link LeaveRequestController} — chỉ routing, status code,
 * validate DTO. Logic đã phủ ở LeaveRequestServiceTest.
 *
 * <p>Khác các controller trước: endpoint {@code list()} nhận thẳng
 * {@code Authentication} làm tham số (không qua SecurityContextHolder trong
 * service) và service được gọi khác nhau tuỳ role.
 *
 * <p><b>Lưu ý quan trọng đã phát hiện khi chạy thật:</b> {@code addFilters =
 * false} tắt toàn bộ filter chain của Spring Security — kể cả filter làm
 * nhiệm vụ đưa {@code Authentication} từ {@code SecurityContextHolder} vào
 * {@code HttpServletRequest.getUserPrincipal()} (nơi Spring MVC đọc để resolve
 * tham số {@code Authentication} thô, không có {@code @AuthenticationPrincipal}).
 * Vì vậy {@code SecurityMockMvcRequestPostProcessors.user(...)} — vốn chỉ set
 * {@code SecurityContextHolder} — KHÔNG đủ ở đây, tham số {@code auth} sẽ resolve
 * ra null và {@code LeaveRequestController.has(auth, role)} ném NPE (500). Phải
 * gắn thẳng {@code Authentication} vào request bằng
 * {@code MockMvcRequestBuilders...principal(authentication)} — cách này set
 * trực tiếp lên request, không phụ thuộc filter chain.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = LeaveRequestController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class LeaveRequestControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private LeaveRequestService svc;

    /** Dựng Authentication giả có đúng 1 role, gắn thẳng vào request qua .principal(). */
    private Authentication authWithRole(String role) {
        return new UsernamePasswordAuthenticationToken(
            "user1", "N/A", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private CreateLeaveRequestRequest validCreateReq() {
        CreateLeaveRequestRequest req = new CreateLeaveRequestRequest();
        req.setType("ANNUAL");
        req.setStartDate(LocalDate.now().plusDays(5));
        req.setEndDate(LocalDate.now().plusDays(10));
        req.setReason("Nghỉ phép năm");
        return req;
    }

    @Nested
    class ListByRole {

        @Test
        void asResourceManager_callsListAll() throws Exception {
            when(svc.listAll(isNull(), isNull(), isNull())).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/leave-requests").principal(authWithRole("RESOURCE_MANAGER")))
                .andExpect(status().isOk());

            verify(svc).listAll(null, null, null);
            verify(svc, never()).listMine(any(), any(), any());
        }

        @Test
        void asDirector_callsListAll() throws Exception {
            when(svc.listAll(isNull(), isNull(), isNull())).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/leave-requests").principal(authWithRole("DIRECTOR")))
                .andExpect(status().isOk());

            verify(svc).listAll(null, null, null);
        }

        @Test
        void asTeamLead_callsListForTeamLead() throws Exception {
            when(svc.listForTeamLead(isNull(), isNull(), isNull())).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/leave-requests").principal(authWithRole("TEAM_LEAD")))
                .andExpect(status().isOk());

            verify(svc).listForTeamLead(null, null, null);
        }

        @Test
        void asStaff_callsListMine() throws Exception {
            when(svc.listMine(isNull(), isNull(), isNull())).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/leave-requests").principal(authWithRole("STAFF")))
                .andExpect(status().isOk());

            verify(svc).listMine(null, null, null);
        }

        @Test
        void passesStatusAndDateRangeParams() throws Exception {
            LocalDate from = LocalDate.of(2026, 1, 1);
            LocalDate to = LocalDate.of(2026, 12, 31);
            when(svc.listMine(eq("PENDING"), eq(from), eq(to))).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/leave-requests")
                    .principal(authWithRole("STAFF"))
                    .param("status", "PENDING")
                    .param("from", "2026-01-01")
                    .param("to", "2026-12-31"))
                .andExpect(status().isOk());

            verify(svc).listMine("PENDING", from, to);
        }
    }

    @Nested
    class Create {

        @Test
        void whenReasonBlank_returns400() throws Exception {
            CreateLeaveRequestRequest req = validCreateReq();
            req.setReason(""); // @NotBlank

            mockMvc.perform(post("/api/leave-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).create(any());
        }

        @Test
        void whenStartDateMissing_returns400() throws Exception {
            CreateLeaveRequestRequest req = validCreateReq();
            req.setStartDate(null); // @NotNull

            mockMvc.perform(post("/api/leave-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns201() throws Exception {
            LeaveRequestDto dto = LeaveRequestDto.builder().id(1L).status("PENDING").build();
            when(svc.create(any())).thenReturn(dto);

            mockMvc.perform(post("/api/leave-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class UpdateAndCancel {

        @Test
        void update_whenReasonTooLong_returns400() throws Exception {
            CreateLeaveRequestRequest req = validCreateReq();
            req.setReason("a".repeat(256)); // @Size(max=255)

            mockMvc.perform(put("/api/leave-requests/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).update(anyLong(), any());
        }

        @Test
        void update_whenValid_returns200() throws Exception {
            mockMvc.perform(put("/api/leave-requests/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isOk());

            verify(svc).update(eq(1L), any(CreateLeaveRequestRequest.class));
        }

        @Test
        void cancel_returns200() throws Exception {
            mockMvc.perform(patch("/api/leave-requests/{id}/cancel", 1L))
                .andExpect(status().isOk());

            verify(svc).cancel(1L);
        }
    }

    @Nested
    class Decide {

        @Test
        void whenDecisionBlank_returns400() throws Exception {
            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setDecision(""); // @NotBlank

            mockMvc.perform(patch("/api/leave-requests/{id}/decision", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).decide(anyLong(), any());
        }

        @Test
        void whenDecisionNotApproveOrReject_returns400() throws Exception {
            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setDecision("MAYBE"); // @Pattern

            mockMvc.perform(patch("/api/leave-requests/{id}/decision", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns200() throws Exception {
            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setDecision("APPROVE");
            LeaveDecisionResponse resp = LeaveDecisionResponse.builder()
                .request(LeaveRequestDto.builder().id(1L).status("ACCEPTED").build())
                .build();
            when(svc.decide(eq(1L), any())).thenReturn(resp);

            mockMvc.perform(patch("/api/leave-requests/{id}/decision", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Reopen {

        @Test
        void whenNoBody_stillReaches200() throws Exception {
            // @RequestBody(required = false) -> body có thể thiếu hẳn.
            mockMvc.perform(patch("/api/leave-requests/{id}/reopen", 1L))
                .andExpect(status().isOk());

            verify(svc).reopen(eq(1L), isNull());
        }

        @Test
        void whenBodyPresent_passesThrough() throws Exception {
            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setReason("Xem lại giúp");

            mockMvc.perform(patch("/api/leave-requests/{id}/reopen", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).reopen(eq(1L), any(LeaveDecisionRequest.class));
        }
    }
}
