package com.g105.prms_backend.model.dto.hr;

import java.util.UUID;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TeamOptionDto {

    UUID id;
    String name;
}
