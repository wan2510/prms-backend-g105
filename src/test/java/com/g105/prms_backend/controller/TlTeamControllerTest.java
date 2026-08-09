package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.g105.prms_backend.model.dto.team.TlAssignRequest;
import com.g105.prms_backend.service.TlTeamService;

/**
 * Slice test cho {@link TlTeamController} — chỉ routing/status/validate.
 * Logic đã phủ ở TlTeamServiceTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = TlTeamController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class TlTeamControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private TlTeamService svc;

    private TlAssignRequest validReq() {
        TlAssignRequest req = new TlAssignRequest();
        req.setStaffId(10);
        req.setProjectId(100L);
        req.setAllocationPercent(50);
        req.setStartDate(LocalDate.of(2026, 2, 1));
        req.setEndDate(LocalDate.of(2026, 3, 1));
        return req;
    }

    @Nested
    class ReadEndpoints {

        @Test
        void members_returns200() throws Exception {
            when(svc.listMembers()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/tl/team/members"))
                .andExpect(status().isOk());
        }

        @Test
        void staffCandidates_returns200() throws Exception {
            when(svc.listStaffCandidates()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/tl/team/staff-candidates"))
                .andExpect(status().isOk());
        }

        @Test
        void projects_returns200() throws Exception {
            when(svc.assignableProjects()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/tl/team/projects"))
                .andExpect(status().isOk());
        }

        @Test
        void memberAssignments_returns200() throws Exception {
            when(svc.memberAssignments(10)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/tl/team/members/{staffId}/assignments", 10))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Assign {

        @Test
        void whenAllocationPercentZero_returns400() throws Exception {
            TlAssignRequest req = validReq();
            req.setAllocationPercent(0); // @Min(1)

            mockMvc.perform(post("/api/tl/team/assignments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).assign(any());
        }

        @Test
        void whenAllocationPercentOver100_returns400() throws Exception {
            TlAssignRequest req = validReq();
            req.setAllocationPercent(101); // @Max(100)

            mockMvc.perform(post("/api/tl/team/assignments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenStaffIdMissing_returns400() throws Exception {
            TlAssignRequest req = validReq();
            req.setStaffId(null); // @NotNull

            mockMvc.perform(post("/api/tl/team/assignments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns201() throws Exception {
            mockMvc.perform(post("/api/tl/team/assignments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isCreated());

            verify(svc).assign(any(TlAssignRequest.class));
        }
    }

    @Nested
    class Remove {

        @Test
        void returns204NoContent() throws Exception {
            mockMvc.perform(delete("/api/tl/team/assignments/{id}", 1L))
                .andExpect(status().isNoContent());

            verify(svc).removeAssignment(1L);
        }
    }
}
