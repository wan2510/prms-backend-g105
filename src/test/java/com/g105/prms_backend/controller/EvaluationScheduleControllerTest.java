package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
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
import com.g105.prms_backend.model.dto.skill.CreateEvaluationScheduleRequest;
import com.g105.prms_backend.model.dto.skill.EvaluationScheduleDto;
import com.g105.prms_backend.model.dto.skill.RespondScheduleRequest;
import com.g105.prms_backend.model.dto.skill.SkillRequestDto;
import com.g105.prms_backend.model.dto.skill.TlEvaluationRequest;
import com.g105.prms_backend.service.EvaluationScheduleService;

/**
 * Slice test cho {@link EvaluationScheduleController}. Cùng lưu ý về
 * Authentication thô như các controller trước: dùng {@code .principal(...)}.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = EvaluationScheduleController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class EvaluationScheduleControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private EvaluationScheduleService svc;

    private Authentication authWithRole(String role) {
        return new UsernamePasswordAuthenticationToken(
            "user1", "N/A", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private CreateEvaluationScheduleRequest validCreateReq() {
        return CreateEvaluationScheduleRequest.builder()
            .staffId(10)
            .proposedTime(OffsetDateTime.now().plusDays(2))
            .scope("Java core review")
            .build();
    }

    @Nested
    class ListByRole {

        @Test
        void asTeamLead_passesScopeTL() throws Exception {
            when(svc.list("TL", null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/evaluation-schedules").principal(authWithRole("TEAM_LEAD")))
                .andExpect(status().isOk());

            verify(svc).list("TL", null);
        }

        @Test
        void asStaff_passesScopeSelf() throws Exception {
            when(svc.list("SELF", null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/evaluation-schedules").principal(authWithRole("STAFF")))
                .andExpect(status().isOk());

            verify(svc).list("SELF", null);
        }
    }

    @Nested
    class Create {

        @Test
        void whenScopeBlank_returns400() throws Exception {
            CreateEvaluationScheduleRequest req = validCreateReq();
            req.setScope(""); // @NotBlank

            mockMvc.perform(post("/api/evaluation-schedules")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).create(any());
        }

        @Test
        void whenProposedTimeMissing_returns400() throws Exception {
            CreateEvaluationScheduleRequest req = validCreateReq();
            req.setProposedTime(null); // @NotNull

            mockMvc.perform(post("/api/evaluation-schedules")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns201() throws Exception {
            when(svc.create(any())).thenReturn(EvaluationScheduleDto.builder().id(1L).status("PENDING").build());

            mockMvc.perform(post("/api/evaluation-schedules")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class Respond {

        @Test
        void whenDecisionNotAcceptOrDecline_returns400() throws Exception {
            RespondScheduleRequest req = RespondScheduleRequest.builder().decision("MAYBE").build();

            mockMvc.perform(patch("/api/evaluation-schedules/{id}/respond", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).respond(anyLong(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            RespondScheduleRequest req = RespondScheduleRequest.builder().decision("ACCEPT").build();
            when(svc.respond(eq(1L), any())).thenReturn(EvaluationScheduleDto.builder().id(1L).build());

            mockMvc.perform(patch("/api/evaluation-schedules/{id}/respond", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Withdraw {

        @Test
        void returns200() throws Exception {
            when(svc.withdraw(1L)).thenReturn(EvaluationScheduleDto.builder().id(1L).build());

            mockMvc.perform(patch("/api/evaluation-schedules/{id}/withdraw", 1L))
                .andExpect(status().isOk());

            verify(svc).withdraw(1L);
        }
    }

    @Nested
    class RecordResult {

        private TlEvaluationRequest validResultReq() {
            return TlEvaluationRequest.builder()
                .assessedLevelId(2)
                .comments("Nắm vững kiến thức")
                .recommendation("UPGRADE")
                .build();
        }

        @Test
        void whenRecommendationInvalid_returns400() throws Exception {
            TlEvaluationRequest req = validResultReq();
            req.setRecommendation("MAYBE"); // @Pattern

            mockMvc.perform(post("/api/evaluation-schedules/{id}/result", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).recordResult(anyLong(), any());
        }

        @Test
        void whenCommentsBlank_returns400() throws Exception {
            TlEvaluationRequest req = validResultReq();
            req.setComments(""); // @NotBlank

            mockMvc.perform(post("/api/evaluation-schedules/{id}/result", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns200() throws Exception {
            when(svc.recordResult(eq(1L), any())).thenReturn(SkillRequestDto.builder().id(1L).build());

            mockMvc.perform(post("/api/evaluation-schedules/{id}/result", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validResultReq())))
                .andExpect(status().isOk());
        }
    }
}
