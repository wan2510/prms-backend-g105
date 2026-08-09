package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.conflict.CastVoteRequest;
import com.g105.prms_backend.model.dto.conflict.CloseConflictRequest;
import com.g105.prms_backend.model.dto.conflict.ConflictCaseDto;
import com.g105.prms_backend.model.dto.conflict.ProposeResolutionRequest;
import com.g105.prms_backend.model.dto.conflict.RaiseConflictFlagRequest;
import com.g105.prms_backend.service.ConflictService;

/**
 * Slice test cho {@link ConflictController} — chỉ kiểm tra routing, status code,
 * và validate request DTO. Logic nghiệp vụ (điều kiện chuyển trạng thái, phân
 * quyền theo role trong service, mapping UI↔DB...) đã được phủ ở
 * {@code ConflictServiceTest}, không lặp lại ở đây.
 *
 * <p>LƯU Ý API MỚI (Spring Boot 4.0 / Spring Framework 7):
 * <ul>
 *   <li>{@code @WebMvcTest}/{@code @AutoConfigureMockMvc} chuyển sang package
 *       {@code org.springframework.boot.webmvc.test.autoconfigure} (khác hẳn
 *       {@code org.springframework.boot.test.autoconfigure.web.servlet} ở Boot 3.x).</li>
 *   <li>{@code @MockBean} (spring-boot-test) đã bị loại bỏ hoàn toàn ở 4.0.0,
 *       thay bằng {@code @MockitoBean} (spring-test).</li>
 * </ul>
 *
 * <p>{@code addFilters = false} chỉ tắt việc ÁP DỤNG filter thật lúc xử lý
 * request — KHÔNG ngăn Spring cố khởi tạo bean {@code JwtFilter} lúc load
 * context (vì {@code @WebMvcTest} mặc định component-scan luôn cả bean kiểu
 * {@code jakarta.servlet.Filter}, không chỉ Controller). Do {@code JwtFilter}
 * cần {@code JwtUtil}/{@code CustomUserDetailsService} (kéo theo
 * {@code UserAccountRepository} không tồn tại trong slice test), phải loại nó
 * khỏi phạm vi quét bằng {@code excludeFilters} bên dưới, nếu không context sẽ
 * load lỗi {@code NoSuchBeanDefinitionException} trước khi chạy được request nào.
 *
 * <p>Test này KHÔNG kiểm tra hành vi {@code @PreAuthorize} (401/403); việc đó
 * thuộc phạm vi integration test (*IT.java) chạy full context.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = ConflictController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class ConflictControllerTest {

    @Autowired private MockMvc mockMvc;
    // Không @Autowired ObjectMapper từ context: ở Spring Boot 4.0 (modular hoá),
    // bean ObjectMapper không chắc có sẵn trong mọi @WebMvcTest slice (đã gặp
    // NoSuchBeanDefinitionException thực tế khi chạy). Các DTO ở đây chỉ có
    // field String, không cần cấu hình Jackson đặc biệt (JavaTimeModule...),
    // nên tự tạo trực tiếp là đủ và tránh phụ thuộc vào context.
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private ConflictService conflictService;

    @Nested
    class ListAndDetail {

        @Test
        void list_returns200WithBody() throws Exception {
            when(conflictService.list(null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/conflicts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        }

        @Test
        void list_passesStatusQueryParamThrough() throws Exception {
            when(conflictService.list("DETECTED")).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/conflicts").param("status", "DETECTED"))
                .andExpect(status().isOk());

            verify(conflictService).list("DETECTED");
        }

        @Test
        void detail_returns200() throws Exception {
            ConflictCaseDto dto = ConflictCaseDto.builder().caseId(1L).build();
            when(conflictService.detail(1L)).thenReturn(dto);

            mockMvc.perform(get("/api/conflicts/{id}", 1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caseId").value(1));
        }

        @Test
        void staffTimeline_routesStaffIdCorrectly() throws Exception {
            mockMvc.perform(get("/api/conflicts/timeline/staff/{staffId}", 42))
                .andExpect(status().isOk());

            verify(conflictService).staffTimeline(eq(42), any(), any());
        }
    }

    @Nested
    class ProposeValidation {

        @Test
        void propose_whenOptionTypeBlank_returns400() throws Exception {
            ProposeResolutionRequest req = new ProposeResolutionRequest();
            req.setOptionType(""); // @NotBlank -> phải bị chặn trước khi vào service

            mockMvc.perform(post("/api/conflicts/{id}/proposals", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(conflictService, never()).propose(anyLong(), any());
        }

        @Test
        void propose_whenValid_returns200AndCallsService() throws Exception {
            ProposeResolutionRequest req = new ProposeResolutionRequest();
            req.setOptionType("REDUCE_ALLOCATION");
            req.setDescription("Giảm tải xuống 50%");

            mockMvc.perform(post("/api/conflicts/{id}/proposals", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(conflictService).propose(eq(1L), any(ProposeResolutionRequest.class));
        }
    }

    @Nested
    class CastVoteValidation {

        @Test
        void vote_whenDecisionNotApproveOrReject_returns400() throws Exception {
            // @Pattern(regexp = "APPROVE|REJECT") trong CastVoteRequest phải chặn giá trị lạ.
            CastVoteRequest req = new CastVoteRequest();
            req.setDecision("MAYBE");

            mockMvc.perform(post("/api/conflicts/proposals/{proposalId}/vote", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(conflictService, never()).castVote(anyLong(), any());
        }

        @Test
        void vote_whenDecisionBlank_returns400() throws Exception {
            CastVoteRequest req = new CastVoteRequest();
            req.setDecision("");

            mockMvc.perform(post("/api/conflicts/proposals/{proposalId}/vote", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void vote_whenCommentExceeds300Chars_returns400() throws Exception {
            // @Size(max = 300) trên comment.
            CastVoteRequest req = new CastVoteRequest();
            req.setDecision("APPROVE");
            req.setComment("a".repeat(301));

            mockMvc.perform(post("/api/conflicts/proposals/{proposalId}/vote", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void vote_whenValid_returns200() throws Exception {
            CastVoteRequest req = new CastVoteRequest();
            req.setDecision("APPROVE");

            mockMvc.perform(post("/api/conflicts/proposals/{proposalId}/vote", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(conflictService).castVote(eq(1L), any(CastVoteRequest.class));
        }
    }

    @Nested
    class RaiseFlag {

        @Test
        void raiseFlag_whenDescriptionBlank_returns400() throws Exception {
            RaiseConflictFlagRequest req = new RaiseConflictFlagRequest();
            req.setConflictType("OTHER");
            req.setDescription(""); // @NotBlank

            mockMvc.perform(post("/api/conflicts/raise-flag")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(conflictService, never()).raiseFlag(any());
        }

        @Test
        void raiseFlag_whenValid_returns200WithBody() throws Exception {
            RaiseConflictFlagRequest req = new RaiseConflictFlagRequest();
            req.setConflictType("SKILL_MISMATCH");
            req.setDescription("Không đủ kỹ năng");

            ConflictCaseDto responseDto = ConflictCaseDto.builder().caseId(5L).build();
            when(conflictService.raiseFlag(any())).thenReturn(responseDto);

            mockMvc.perform(post("/api/conflicts/raise-flag")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caseId").value(5));
        }
    }

    @Nested
    class CloseConflict {

        @Test
        void close_whenActionBlank_returns400() throws Exception {
            CloseConflictRequest req = new CloseConflictRequest();
            req.setAction(""); // @NotBlank

            mockMvc.perform(post("/api/conflicts/{id}/close", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(conflictService, never()).close(anyLong(), any());
        }

        @Test
        void close_whenValid_returns200() throws Exception {
            CloseConflictRequest req = new CloseConflictRequest();
            req.setAction("RESOLVE");

            mockMvc.perform(post("/api/conflicts/{id}/close", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

            verify(conflictService).close(eq(1L), any(CloseConflictRequest.class));
        }
    }

    @Nested
    class Dashboard {

        @Test
        void dashboardStats_returns200() throws Exception {
            mockMvc.perform(get("/api/conflicts/dashboard/stats"))
                .andExpect(status().isOk());
        }

        @Test
        void dashboardResourcePool_returns200WithArray() throws Exception {
            when(conflictService.getDashboardResourcePool()).thenReturn(List.of());

            mockMvc.perform(get("/api/conflicts/dashboard/resource-pool"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        }
    }
}
