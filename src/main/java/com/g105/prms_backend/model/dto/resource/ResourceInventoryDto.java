package com.g105.prms_backend.model.dto.resource;

import java.util.List;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourceInventoryDto {
    private Integer id;
    private String name;
    private String email;
    private String department;
    private String position;
    private String level;
    private List<String> skills;
    private int allocationPercent;
    private String currentProject; // null nếu chưa được assign vào project nào
    private String status; // "available", "allocated", "over", "on_leave"
}