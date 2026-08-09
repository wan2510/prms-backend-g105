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
import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.skill.CreateSkillRequestRequest;
import com.g105.prms_backend.model.dto.skill.HrSkillDecisionRequest;
import com.g105.prms_backend.model.dto.skill.SkillRequestDto;
import com.g105.prms_backend.service.SkillRequestService;

/**
 * Slice test cho {@link SkillRequestController}. Cùng lưu ý về tham số
 * {@code Authentication} thô như LeaveRequestControllerTest: phải gắn bằng
 * {@code .principal(...)}, không dùng
 * {@code SecurityMockMvcRequestPostProcessors.user(...)} (không hoạt động khi
 * {@code addFilters = false}).
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = SkillRequestController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class SkillRequestControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private SkillRequestService svc;

    private Authentication authWithRole(String role) {
        return new UsernamePasswordAuthenticationToken(
            "user1", "N/A", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private CreateSkillRequestRequest validCreateReq() {
        CreateSkillRequestRequest req = new CreateSkillRequestRequest();
        req.setSkillsetId(1);
        req.setRequestedLevelId(2);
        req.setJustification("Đã làm dự án lớn");
        return req;
    }

    @Nested
    class ListByRole {

        @Test
        void asHr_resolvesScopeHr() throws Exception {
            when(svc.list(eq("HR"), isNull(), isNull())).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/skill-requests").principal(authWithRole("HR")))
                .andExpect(status().isOk());

            verify(svc).list("HR", null, null);
        }

        @Test
        void asTeamLead_resolvesScopeTl() throws Exception {
            when(svc.list(eq("TL"), isNull(), isNull())).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/skill-requests").principal(authWithRole("TEAM_LEAD")))
                .andExpect(status().isOk());

            verify(svc).list("TL", null, null);
        }

        @Test
        void asStaff_resolvesScopeSelf() throws Exception {
            when(svc.list(eq("SELF"), isNull(), isNull())).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/skill-requests").principal(authWithRole("STAFF")))
                .andExpect(status().isOk());

            verify(svc).list("SELF", null, null);
        }

        @Test
        void hrRoleTakesPriorityWhenMultipleRolesPresent() throws Exception {
            // scopeOf() check HR trước TEAM_LEAD -> user có cả 2 role thì tính là HR.
            Authentication multiRole = new UsernamePasswordAuthenticationToken(
                "user1", "N/A", List.of(
                    new SimpleGrantedAuthority("ROLE_TEAM_LEAD"),
                    new SimpleGrantedAuthority("ROLE_HR")));
            when(svc.list(eq("HR"), isNull(), isNull())).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/skill-requests").principal(multiRole))
                .andExpect(status().isOk());

            verify(svc).list("HR", null, null);
        }
    }

    @Nested
    class Detail {

        @Test
        void detail_returns200() throws Exception {
            when(svc.detail(1L)).thenReturn(SkillRequestDto.builder().id(1L).build());

            mockMvc.perform(get("/api/skill-requests/{id}", 1L))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class Create {

        @Test
        void whenSkillsetIdMissing_returns400() throws Exception {
            CreateSkillRequestRequest req = validCreateReq();
            req.setSkillsetId(null); // @NotNull

            mockMvc.perform(post("/api/skill-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).create(any());
        }

        @Test
        void whenValid_returns201() throws Exception {
            when(svc.create(any())).thenReturn(SkillRequestDto.builder().id(1L).status("PENDING").build());

            mockMvc.perform(post("/api/skill-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isCreated());
        }
    }

    @Nested
    class UpdateAndCancel {

        @Test
        void update_whenRequestedLevelIdMissing_returns400() throws Exception {
            CreateSkillRequestRequest req = validCreateReq();
            req.setRequestedLevelId(null); // @NotNull

            mockMvc.perform(put("/api/skill-requests/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).update(anyLong(), any());
        }

        @Test
        void update_whenValid_returns200() throws Exception {
            mockMvc.perform(put("/api/skill-requests/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isOk());

            verify(svc).update(eq(1L), any(CreateSkillRequestRequest.class));
        }

        @Test
        void cancel_returns200() throws Exception {
            mockMvc.perform(patch("/api/skill-requests/{id}/cancel", 1L))
                .andExpect(status().isOk());

            verify(svc).cancel(1L);
        }
    }

    @Nested
    class Decide {

        @Test
        void whenDecisionBlank_returns400() throws Exception {
            HrSkillDecisionRequest req = new HrSkillDecisionRequest();
            req.setDecision(""); // @NotBlank

            mockMvc.perform(patch("/api/skill-requests/{id}/decision", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).decide(anyLong(), any());
        }

        @Test
        void whenValid_returns200() throws Exception {
            HrSkillDecisionRequest req = new HrSkillDecisionRequest();
            req.setDecision("APPROVE");

            mockMvc.perform(patch("/api/skill-requests/{id}/decision", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(svc).decide(eq(1L), any(HrSkillDecisionRequest.class));
        }
    }
}
