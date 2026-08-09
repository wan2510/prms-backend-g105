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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.g105.prms_backend.model.dto.requirement.CreateResourceRequirementRequest;
import com.g105.prms_backend.model.dto.requirement.HiringDecisionRequest;
import com.g105.prms_backend.model.dto.requirement.HiringRequestDto;
import com.g105.prms_backend.model.dto.requirement.HrStatusUpdateRequest;
import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.service.ResourceRequirementService;

/**
 * Slice test cho {@link HiringRequirementController}. Cùng lưu ý về
 * {@code Authentication} thô như LeaveRequest/SkillRequest: dùng
 * {@code .principal(...)}, không dùng
 * {@code SecurityMockMvcRequestPostProcessors.user(...)}.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = HiringRequirementController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class HiringRequirementControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private ResourceRequirementService svc;

    private Authentication authWithRole(String role) {
        return new UsernamePasswordAuthenticationToken(
            "user1", "N/A", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private CreateResourceRequirementRequest validReq() {
        CreateResourceRequirementRequest req = new CreateResourceRequirementRequest();
        req.setJobPositionId(5);
        req.setHeadcount(2);
        req.setJustification("Dự án mới cần bổ sung");
        var skill = new CreateResourceRequirementRequest.SkillRequestDto();
        skill.setSkillName("Java");
        req.setSkills(List.of(skill));
        return req;
    }

    @Nested
    class ListByRole {

        @Test
        void asResourceManager_passesRmScopeTrue() throws Exception {
            when(svc.listFor(true, null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/hiring-requirements").principal(authWithRole("RESOURCE_MANAGER")))
                .andExpect(status().isOk());

            verify(svc).listFor(true, null);
        }

        @Test
        void asDirector_passesRmScopeFalse() throws Exception {
            when(svc.listFor(false, null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/hiring-requirements").principal(authWithRole("DIRECTOR")))
                .andExpect(status().isOk());

            verify(svc).listFor(false, null);
        }

        @Test
        void asHr_passesRmScopeFalse() throws Exception {
            when(svc.listFor(false, null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/hiring-requirements").principal(authWithRole("HR")))
                .andExpect(status().isOk());

            verify(svc).listFor(false, null);
        }

        @Test
        void passesStatusParam() throws Exception {
            when(svc.listFor(true, "PENDING")).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/hiring-requirements")
                    .principal(authWithRole("RESOURCE_MANAGER"))
                    .param("status", "PENDING"))
                .andExpect(status().isOk());

            verify(svc).listFor(true, "PENDING");
        }
    }

    @Nested
    class Create {

        @Test
        void whenSkillsEmpty_returns400() throws Exception {
            CreateResourceRequirementRequest req = validReq();
            req.setSkills(List.of()); // @NotEmpty

            mockMvc.perform(post("/api/hiring-requirements")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).createRequirement(any());
        }

        @Test
        void whenJustificationBlank_returns400() throws Exception {
            CreateResourceRequirementRequest req = validReq();
            req.setJustification(""); // @NotBlank

            mockMvc.perform(post("/api/hiring-requirements")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenHeadcountZero_returns400() throws Exception {
            CreateResourceRequirementRequest req = validReq();
            req.setHeadcount(0); // @Min(1)

            mockMvc.perform(post("/api/hiring-requirements")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void whenValid_returns201() throws Exception {
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).status("PENDING").build();
            when(svc.createRequirement(any())).thenReturn(hr);
            when(svc.toDto(hr)).thenReturn(HiringRequestDto.builder().id(1L).status("PENDING").build());

            mockMvc.perform(post("/api/hiring-requirements")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class Update {

        @Test
        void whenJobPositionIdMissing_returns400() throws Exception {
            CreateResourceRequirementRequest req = validReq();
            req.setJobPositionId(null); // @NotNull

            mockMvc.perform(put("/api/hiring-requirements/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).updateRequirement(anyLong(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).build();
            when(svc.updateRequirement(eq(1L), any())).thenReturn(hr);
            when(svc.toDto(hr)).thenReturn(HiringRequestDto.builder().id(1L).build());

            mockMvc.perform(put("/api/hiring-requirements/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validReq())))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Decide {

        @Test
        void whenDecisionNotApprovedOrRejected_returns400() throws Exception {
            HiringDecisionRequest req = new HiringDecisionRequest();
            req.setDecision("MAYBE"); // @Pattern

            mockMvc.perform(patch("/api/hiring-requirements/{id}/decision", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).decide(anyLong(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            HiringDecisionRequest req = new HiringDecisionRequest();
            req.setDecision("APPROVED");

            mockMvc.perform(patch("/api/hiring-requirements/{id}/decision", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).decide(eq(1L), any(HiringDecisionRequest.class));
        }
    }

    @Nested
    class UpdateHrStatusEndpoint {

        @Test
        void whenStatusNotInPattern_returns400() throws Exception {
            HrStatusUpdateRequest req = new HrStatusUpdateRequest();
            req.setStatus("INPROGRESS"); // đã bỏ khỏi CHECK constraint -> @Pattern chặn luôn từ tầng DTO

            mockMvc.perform(patch("/api/hiring-requirements/{id}/hr-status", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).updateHrStatus(anyLong(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            HrStatusUpdateRequest req = new HrStatusUpdateRequest();
            req.setStatus("FULFILLED");

            mockMvc.perform(patch("/api/hiring-requirements/{id}/hr-status", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).updateHrStatus(eq(1L), any(HrStatusUpdateRequest.class));
        }
    }
}
