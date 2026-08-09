package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
import com.g105.prms_backend.model.dto.timesheet.CreateTimesheetRequest;
import com.g105.prms_backend.model.dto.timesheet.TimesheetDecisionRequest;
import com.g105.prms_backend.service.TimesheetService;

/**
 * Slice test cho {@link TimesheetController}. Cùng lưu ý về Authentication
 * thô như LeaveRequest/SkillRequest/HiringRequirement: dùng
 * {@code .principal(...)}, không dùng
 * {@code SecurityMockMvcRequestPostProcessors.user(...)}.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = TimesheetController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class TimesheetControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private TimesheetService svc;

    private Authentication authWithRole(String role) {
        return new UsernamePasswordAuthenticationToken(
            "user1", "N/A", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private CreateTimesheetRequest validCreateReq() {
        CreateTimesheetRequest req = new CreateTimesheetRequest();
        req.setProjectId(100L);
        req.setWorkDate(LocalDate.of(2026, 2, 1));
        req.setLoggedHours(new BigDecimal("8"));
        return req;
    }

    @Nested
    class StaffEndpoints {

        @Test
        void mine_returns200() throws Exception {
            when(svc.listMine(null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/timesheets/mine"))
                .andExpect(status().isOk());
        }

        @Test
        void myProjects_returns200() throws Exception {
            when(svc.myProjectOptions()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/timesheets/my-projects"))
                .andExpect(status().isOk());
        }

        @Test
        void create_whenLoggedHoursZero_returns400() throws Exception {
            CreateTimesheetRequest req = validCreateReq();
            req.setLoggedHours(BigDecimal.ZERO); // @DecimalMin exclusive 0

            mockMvc.perform(post("/api/timesheets")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).create(any());
        }

        @Test
        void create_whenLoggedHoursOver24_returns400() throws Exception {
            CreateTimesheetRequest req = validCreateReq();
            req.setLoggedHours(new BigDecimal("25")); // @DecimalMax 24

            mockMvc.perform(post("/api/timesheets")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void create_whenValid_returns201() throws Exception {
            when(svc.create(any())).thenReturn(
                com.g105.prms_backend.model.dto.timesheet.TimesheetDto.builder()
                    .timesheetId(1L).status("SUBMITTED").build());

            mockMvc.perform(post("/api/timesheets")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isCreated());
        }

        @Test
        void delete_returns204NoContent() throws Exception {
            mockMvc.perform(delete("/api/timesheets/{id}", 1L))
                .andExpect(status().isNoContent());

            verify(svc).delete(1L);
        }
    }

    @Nested
    class ReviewerEndpoints {

        @Test
        void review_asProjectManager_passesScopePM() throws Exception {
            when(svc.listForReview("PM", null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/timesheets/review").principal(authWithRole("PROJECT_MANAGER")))
                .andExpect(status().isOk());

            verify(svc).listForReview("PM", null);
        }

        @Test
        void review_asTeamLead_passesScopeTL() throws Exception {
            when(svc.listForReview("TL", null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/timesheets/review").principal(authWithRole("TEAM_LEAD")))
                .andExpect(status().isOk());

            verify(svc).listForReview("TL", null);
        }

        @Test
        void decide_whenDecisionBlank_returns400() throws Exception {
            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision(""); // @NotBlank

            mockMvc.perform(patch("/api/timesheets/{id}/decision", 1L)
                    .principal(authWithRole("TEAM_LEAD"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).decide(anyLong(), any(), any());
        }

        @Test
        void decide_asTeamLead_passesScopeTL() throws Exception {
            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision("APPROVE");

            mockMvc.perform(patch("/api/timesheets/{id}/decision", 1L)
                    .principal(authWithRole("TEAM_LEAD"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).decide(eq(1L), eq("TL"), any(TimesheetDecisionRequest.class));
        }

        @Test
        void decide_asProjectManager_passesScopePM() throws Exception {
            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision("REJECT");
            req.setRejectReason("Không khớp thực tế");

            mockMvc.perform(patch("/api/timesheets/{id}/decision", 1L)
                    .principal(authWithRole("PROJECT_MANAGER"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).decide(eq(1L), eq("PM"), any(TimesheetDecisionRequest.class));
        }
    }
}
