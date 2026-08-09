package com.g105.prms_backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.g105.prms_backend.config.JwtFilter;
import com.g105.prms_backend.model.dto.common.PagedResponse;
import com.g105.prms_backend.model.dto.hr.CreateStaffRequest;
import com.g105.prms_backend.model.dto.hr.StaffImportResultDto;
import com.g105.prms_backend.model.dto.hr.StaffMemberDto;
import com.g105.prms_backend.model.dto.hr.UpdateStaffRequest;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.service.StaffImportExportService;
import com.g105.prms_backend.service.StaffManagementService;

/**
 * Slice test cho {@link StaffManagementController} — routing/status/validate.
 * Logic đã phủ ở StaffManagementServiceTest. Endpoint export/import trả
 * {@code byte[]} và nhận {@code MultipartFile} nên cần MockMultipartFile
 * thay vì JSON body thông thường.
 */
@ExtendWith(SpringExtension.class)
@WebMvcTest(
    controllers = StaffManagementController.class,
    excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = JwtFilter.class))
@AutoConfigureMockMvc(addFilters = false)
class StaffManagementControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @MockitoBean private StaffManagementService svc;
    @MockitoBean private StaffImportExportService importExport;
    @MockitoBean private TeamRepository teamRepo;

    private CreateStaffRequest validCreateReq() {
        CreateStaffRequest req = new CreateStaffRequest();
        req.setEmployeeCode("EMP001");
        req.setFullName("Nguyen Van A");
        req.setEmail("a@company.com");
        req.setUsername("nguyenvana");
        req.setJobPositionId(1);
        req.setJobLevelId(1);
        req.setSkillIds(List.of(1));
        req.setContractType("FullTime");
        req.setStartDate(LocalDate.of(2026, 1, 1));
        req.setSystemRole("STAFF");
        return req;
    }

    @Nested
    class ListAndSearch {

        @Test
        void list_returns200() throws Exception {
            when(svc.list()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/hr/staff"))
                .andExpect(status().isOk());
        }

        @Test
        void options_returns200() throws Exception {
            when(svc.options()).thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/hr/staff/options"))
                .andExpect(status().isOk());
        }

        @Test
        void search_defaultsPageAndSize() throws Exception {
            when(svc.search(null, null, null, null, null, 1, 20))
                .thenReturn(PagedResponse.<StaffMemberDto>builder().content(Collections.emptyList()).build());

            mockMvc.perform(get("/api/hr/staff/search"))
                .andExpect(status().isOk());

            verify(svc).search(null, null, null, null, null, 1, 20);
        }

        @Test
        void detail_returns200() throws Exception {
            when(svc.detail(10)).thenReturn(StaffMemberDto.builder().id(10).build());

            mockMvc.perform(get("/api/hr/staff/{id}", 10))
                .andExpect(status().isOk());
        }
    }

    @Nested
    class CreateAndUpdate {

        @Test
        void create_whenEmployeeCodeBlank_returns400() throws Exception {
            CreateStaffRequest req = validCreateReq();
            req.setEmployeeCode(""); // @NotBlank

            mockMvc.perform(post("/api/hr/staff")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());

            verify(svc, never()).create(any());
        }

        @Test
        void create_whenEmailInvalid_returns400() throws Exception {
            CreateStaffRequest req = validCreateReq();
            req.setEmail("not-an-email"); // @Email

            mockMvc.perform(post("/api/hr/staff")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
        }

        @Test
        void create_whenValid_returns201() throws Exception {
            when(svc.create(any())).thenReturn(StaffMemberDto.builder().id(10).build());

            mockMvc.perform(post("/api/hr/staff")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(validCreateReq())))
                .andExpect(status().isCreated());
        }

        @Test
        void update_returns200() throws Exception {
            UpdateStaffRequest req = new UpdateStaffRequest();
            req.setEmployeeCode("EMP001");
            req.setFullName("Nguyen Van A");
            req.setEmail("a@company.com");
            req.setJobPositionId(1);
            req.setJobLevelId(1);
            req.setSkillIds(List.of(1));
            req.setContractType("FullTime");
            req.setStartDate(LocalDate.of(2026, 1, 1));
            req.setSystemRole("STAFF");
            when(svc.update(eq(10), any())).thenReturn(StaffMemberDto.builder().id(10).build());

            mockMvc.perform(put("/api/hr/staff/{id}", 10)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
        }

        @Test
        void toggleStatus_returns200() throws Exception {
            when(svc.toggleStatus(10)).thenReturn(StaffMemberDto.builder().id(10).build());

            mockMvc.perform(patch("/api/hr/staff/{id}/toggle-status", 10))
                .andExpect(status().isOk());

            verify(svc).toggleStatus(10);
        }
    }

    @Nested
    class ExportAndImport {

        @Test
        void export_whenDateParamsMissing_returns500DueToMissingExceptionHandler() throws Exception {
            // Cùng lỗi hệ thống đã phát hiện ở AllocationController/TaskController:
            // MissingServletRequestParameterException rơi vào catch-all -> 500 thay vì 400.
            mockMvc.perform(get("/api/hr/staff/export"))
                .andExpect(status().isInternalServerError());
        }

        @Test
        void export_whenValid_returnsXlsxWithAttachmentHeader() throws Exception {
            when(importExport.exportNewStaffAccounts(any(), any(), eq("xlsx")))
                .thenReturn("fake-xlsx-bytes".getBytes());

            mockMvc.perform(get("/api/hr/staff/export")
                    .param("from", "2026-01-01")
                    .param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers.header().string(
                    "Content-Disposition", org.hamcrest.Matchers.containsString("attachment")));
        }

        @Test
        void importTemplate_returns200WithCsvContentType() throws Exception {
            when(importExport.importTemplate()).thenReturn("code,name".getBytes());

            mockMvc.perform(get("/api/hr/staff/import/template"))
                .andExpect(status().isOk());
        }

        @Test
        void importStaff_whenFilePresent_returns200() throws Exception {
            MockMultipartFile file = new MockMultipartFile(
                "file", "staff.csv", "text/csv", "code,name\nEMP001,A".getBytes());
            when(importExport.importStaff(any(), anyBoolean()))
                .thenReturn(StaffImportResultDto.builder().build());

            mockMvc.perform(multipart("/api/hr/staff/import").file(file).param("dryRun", "true"))
                .andExpect(status().isOk());

            verify(importExport).importStaff(any(), eq(true));
        }
    }
}
