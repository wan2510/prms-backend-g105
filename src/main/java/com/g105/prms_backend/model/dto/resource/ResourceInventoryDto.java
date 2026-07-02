package com.g105.prms_backend.model.dto.resource;

import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourceInventoryDto {
    private UUID id;
    private String name;
    private String email;
    private String department;
    private String level;
    private List<String> skills;
    private int allocationPercent;
    private String status; // "available", "allocated", "over", "on_leave"
}