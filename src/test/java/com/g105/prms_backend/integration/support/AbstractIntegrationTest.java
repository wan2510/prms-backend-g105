package com.g105.prms_backend.integration.support;

import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Base class cho mọi integration test (*IT.java). Mọi class con chỉ cần
 * extends — datasource tự lấy từ {@code application-test.properties} (trỏ
 * thẳng vào SQL Server Express cài local trên máy dev, xem
 * {@code AbstractRepositoryTest} để biết đầy đủ lý do đổi từ Testcontainers
 * sang cách này).
 *
 * <p><b>Yêu cầu trước khi chạy:</b> SQL Server Express (instance
 * {@code SQLEXPRESS}) đang chạy trên máy, và đã nạp đủ 3 file schema 1 lần
 * (xem README): {@code db/PRMS_Database.sql}, {@code db/
 * PRMS_Additional_Tables.sql}, {@code fix_schema_gaps.sql}. KHÔNG cần Docker.
 *
 * <p>Khác {@link AbstractRepositoryTest} (chỉ load lát cắt JPA qua
 * {@code @DataJpaTest}), lớp này khởi động TOÀN BỘ Spring context thật
 * ({@code @SpringBootTest}, có cổng HTTP ngẫu nhiên) — dùng cho test luồng
 * nghiệp vụ xuyên suốt Controller→Service→Repository→DB thật, không phải để
 * test riêng lẻ từng câu {@code @Query}.
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {
}
