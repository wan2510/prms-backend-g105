package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.azure.AzureProjectDto;
import com.g105.prms_backend.model.dto.azure.AzureWorkItemDto;
import com.g105.prms_backend.model.dto.azure.AzureWorkItemRequest;
import com.g105.prms_backend.service.AzureDevOpsClient;

import lombok.RequiredArgsConstructor;

/**
 * FE-05 — PM thao tác trực tiếp với Azure DevOps (projects & work items/tasks).
 * Chưa cấu hình Azure → các endpoint trả 503 rõ ràng (xem AzureDevOpsClient).
 */
@RestController
@RequestMapping("/api/pm/azure")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PROJECT_MANAGER')")
public class AzureDevOpsController {

    private final AzureDevOpsClient azure;

    /** Cờ để FE ẩn/hiện phần Azure khi chưa cấu hình. */
    @GetMapping("/status")
    public java.util.Map<String, Boolean> status() {
        return java.util.Map.of("configured", azure.isConfigured());
    }

    @GetMapping("/projects")
    public List<AzureProjectDto> projects() {
        return azure.listProjects();
    }

    @GetMapping("/projects/{project}/work-items")
    public List<AzureWorkItemDto> workItems(@PathVariable String project) {
        return azure.listWorkItems(project);
    }

    @PostMapping("/projects/{project}/work-items")
    public AzureWorkItemDto createWorkItem(@PathVariable String project,
                                           @RequestBody AzureWorkItemRequest req) {
        return azure.createWorkItem(project, req.getWorkItemType(), req.getTitle(), req.getDescription());
    }

    @PatchMapping("/work-items/{id}")
    public AzureWorkItemDto updateWorkItem(@PathVariable long id,
                                           @RequestBody AzureWorkItemRequest req) {
        return azure.updateWorkItem(id, req.getTitle(), req.getState());
    }
}
