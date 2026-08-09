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
import com.g105.prms_backend.model.dto.escalation.CreateEscalationRequest;
import com.g105.prms_backend.model.dto.escalation.DirectorDecisionRequest;
import com.g105.prms_backend.model.dto.escalation.EscalationDto;
import com.g105.prms_backend.model.dto.escalation.ImplementRequest;
import com.g105.prms_backend.service.EscalationService;

/**
 * Slice test cho {@link EscalationController} — chỉ routing, status code,
 * validate DTO. Logic đã phủ ở EscalationServiceTest. Không có tham số
 * Authentication thô nên không cần .principal() như LeaveRequest/SkillRequest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = EscalationController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class EscalationControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private EscalationService svc;

    private CreateEscalationRequest validCreateReq() {
        CreateEscalationRequest req = new CreateEscalationRequest();
        req.setConflictCaseId(100L);
        req.setRecommendedOption("Giảm tải");
        req.setFinalAnalysis("Đã thử mọi phương án nội bộ");
        return req;
    }

    @Nested
    class Create {

        @Test
        void whenConflictCaseIdMissing_returns400() throws Exception {
            CreateEscalationRequest req = validCreateReq();
            req.setConflictCaseId(null); // @NotNull

            mockMvc.perform(post("/api/escalations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).escalate(any());
        }

        @Test
        void whenFinalAnalysisBlank_returns400() throws Exception {
            CreateEscalationRequest req = validCreateReq();
            req.setFinalAnalysis(""); // @NotBlank

            mockMvc.perform(post("/api/escalations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns200WithBody() throws Exception {
            EscalationDto dto = EscalationDto.builder().escalationId(1L).status("PENDING").build();
            when(svc.escalate(any())).thenReturn(dto);

            mockMvc.perform(post("/api/escalations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        }
    }

    @Nested
    class Update {

        @Test
        void whenRecommendedOptionBlank_returns400() throws Exception {
            CreateEscalationRequest req = validCreateReq();
            req.setRecommendedOption(""); // @NotBlank

            mockMvc.perform(put("/api/escalations/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).update(anyLong(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            when(svc.update(eq(1L), any())).thenReturn(EscalationDto.builder().escalationId(1L).build());

            mockMvc.perform(put("/api/escalations/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isOk());

            verify(svc).update(eq(1L), any(CreateEscalationRequest.class));
        }
    }

    @Nested
    class ListAndDetail {

        @Test
        void list_returns200WithArray() throws Exception {
            when(svc.list(null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/escalations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        }

        @Test
        void list_passesStatusParam() throws Exception {
            when(svc.list("PENDING")).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/escalations").param("status", "PENDING"))
                .andExpect(status().isOk());

            verify(svc).list("PENDING");
        }

        @Test
        void detail_returns200() throws Exception {
            when(svc.detail(1L)).thenReturn(EscalationDto.builder().escalationId(1L).build());

            mockMvc.perform(get("/api/escalations/{id}", 1L))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class DecisionAndImplement {

        @Test
        void decision_whenTextBlank_returns400() throws Exception {
            DirectorDecisionRequest req = new DirectorDecisionRequest();
            req.setDecisionText(""); // @NotBlank

            mockMvc.perform(post("/api/escalations/{id}/decision", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).recordDirectorDecision(anyLong(), any());
        }

        @Test
        void decision_whenValid_returns200() throws Exception {
            DirectorDecisionRequest req = new DirectorDecisionRequest();
            req.setDecisionText("Đồng ý phương án");

            mockMvc.perform(post("/api/escalations/{id}/decision", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).recordDirectorDecision(eq(1L), any(DirectorDecisionRequest.class));
        }

        @Test
        void implement_whenNotesBlank_returns400() throws Exception {
            ImplementRequest req = new ImplementRequest();
            req.setImplementationNotes(""); // @NotBlank

            mockMvc.perform(post("/api/escalations/{id}/implement", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).implementDecision(anyLong(), any());
        }

        @Test
        void implement_whenValid_returns200() throws Exception {
            ImplementRequest req = new ImplementRequest();
            req.setImplementationNotes("Đã điều chỉnh phân bổ");

            mockMvc.perform(post("/api/escalations/{id}/implement", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).implementDecision(eq(1L), any(ImplementRequest.class));
        }
    }
}
