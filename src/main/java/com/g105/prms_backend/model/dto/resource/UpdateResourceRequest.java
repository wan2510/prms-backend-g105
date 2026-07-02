package com.g105.prms_backend.model.dto.resource;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateResourceRequest {
    @NotBlank(message = "Level không được để trống")
    private String level;
    private String department;
    private List<String> skills;
    private String note;
}