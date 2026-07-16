package com.g105.prms_backend.model.dto.allocation;



import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectLookupDto {
    private Long id;
    private String name;
}