package com.g105.prms_backend.model.dto.admin;
import lombok.*;
import java.time.OffsetDateTime;


@Data @Builder
public class DictionaryItemDto {
    Integer id;
    String code;
    String name;
    String description;
    Boolean active;       // null cho JobLevel (không có is_active)
    Integer sortOrder;    // chỉ dùng cho JobLevel
    OffsetDateTime createdAt;
    OffsetDateTime updatedAt;
}
