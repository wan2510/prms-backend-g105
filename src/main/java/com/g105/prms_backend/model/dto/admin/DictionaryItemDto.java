package com.g105.prms_backend.model.dto.admin;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data @Builder
public class DictionaryItemDto {
    UUID   id;
    String code;
    String name;
    String description;
    Boolean active;       // null cho JobLevel (không có is_active)
    Short   sortOrder;    // chỉ dùng cho JobLevel
    OffsetDateTime createdAt;
    OffsetDateTime updatedAt;
}
