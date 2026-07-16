package com.g105.prms_backend.model.dto.admin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DictionaryRequest {
    @NotBlank(message = "Code is required")
    @Size(max = 50)
    String code;

    @NotBlank(message = "Name is required")
    @Size(max = 150)
    String name;

    String description;
    Integer sortOrder;   // chỉ dùng cho JobLevel
}
