package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.resourcerequest.CreateResourceRequestRequest;
import com.g105.prms_backend.model.dto.resourcerequest.ResourceRequestDto;
import com.g105.prms_backend.service.ResourceRequestService;

/**
 * Slice test cho {@link ResourceRequestController} — chỉ routing/status code.
 * KHÔNG có test validate 400 vì DTO này cố tình không dùng {@code @Valid}
 * (mọi field tuỳ chọn, service tự bù giá trị mặc định — xem Javadoc
 * CreateResourceRequestRequest). Logic nghiệp vụ đã phủ ở
 * ResourceRequestServiceTest.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = ResourceRequestController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class ResourceRequestControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private ResourceRequestService svc;

    private CreateResourceRequestRequest baseReq() {
        CreateResourceRequestRequest req = new CreateResourceRequestRequest();
        req.setTitle("Cần Backend Dev");
        req.setHeadcount(2);
        return req;
    }

    @Nested
    class GetRequests {

        @Test
        void returns200WithArray() throws Exception {
            when(svc.getRequests(null)).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/resource-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        }

        @Test
        void passesStatusParam() throws Exception {
            when(svc.getRequests("PENDING")).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/resource-requests").param("status", "PENDING"))
                .andExpect(status().isOk());

            verify(svc).getRequests("PENDING");
        }
    }

    @Nested
    class CreateAndUpdate {

        @Test
        void create_returns200WithBody() throws Exception {
            ResourceRequestDto dto = ResourceRequestDto.builder().id(1L).status("PENDING").build();
            when(svc.createRequest(any())).thenReturn(dto);

            mockMvc.perform(post("/api/resource-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(baseReq())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        }

        @Test
        void create_withEmptyBody_stillReaches200() throws Exception {
            // Không có @Valid -> mọi field tuỳ chọn, kể cả body gần như rỗng.
            when(svc.createRequest(any())).thenReturn(ResourceRequestDto.builder().id(1L).build());

            mockMvc.perform(post("/api/resource-requests")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}"))
                .andExpect(status().isOk());
        }

        @Test
        void update_returns200() throws Exception {
            when(svc.updateRequest(eq(1L), any())).thenReturn(
                ResourceRequestDto.builder().id(1L).status("PENDING").build());

            mockMvc.perform(put("/api/resource-requests/{id}", 1L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(baseReq())))
                .andExpect(status().isOk());

            verify(svc).updateRequest(eq(1L), any(CreateResourceRequestRequest.class));
        }
    }

    @Nested
    class SubmitAndRecall {

        @Test
        void submit_returns200() throws Exception {
            mockMvc.perform(post("/api/resource-requests/{id}/submit", 1L))
                .andExpect(status().isOk());

            verify(svc).submitRequest(1L);
        }

        @Test
        void recall_returns200() throws Exception {
            mockMvc.perform(post("/api/resource-requests/{id}/recall", 1L))
                .andExpect(status().isOk());

            verify(svc).recallRequest(1L);
        }
    }
}
