package com.g105.prms_backend.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.hr.HrStaffingReportDto;
import com.g105.prms_backend.service.HrReportService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/hr/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HR')")
public class HrReportController {

        private final HrReportService svc;

        @GetMapping
        public HrStaffingReportDto report(
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
                return svc.report(from, to);
        }

        @GetMapping("/export")
        public ResponseEntity<byte[]> export(
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
                return ResponseEntity.ok()
                                .header(HttpHeaders.CONTENT_DISPOSITION,
                                                "attachment; filename=\"HR_Report_" + from + "_" + to + ".xlsx\"")
                                .contentType(MediaType.parseMediaType(
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                                .body(svc.exportXlsx(from, to));
        }
}
