package com.g105.prms_backend.model.dto.conflict;



import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourcePoolDto {

    private Long id;
    private String name;
    private String role;
    private String level;
    private String project;
    private String status;
}
