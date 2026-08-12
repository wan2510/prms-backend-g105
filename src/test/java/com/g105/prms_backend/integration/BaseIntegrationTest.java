package com.g105.prms_backend.integration;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Nền chung cho toàn bộ integration test L2 và L3 HTTPFlows.
 *
 * <p>Bốn annotation dưới đây quyết định cách cả bộ test chạy:</p>
 * <ul>
 *   <li>{@code @SpringBootTest} — nạp context thật: Controller, Service,
 *       Repository, JwtFilter, @PreAuthorize. Đây chính là "integration" theo
 *       nghĩa L2, khác hẳn unit test vốn mock sạch mọi thứ.</li>
 *   <li>{@code @ActiveProfiles("test")} — bắt buộc, để trỏ sang PRMS_DB_TEST.
 *       Thiếu dòng này là test chạy vào CSDL đang làm việc và ddl-auto xoá sạch.</li>
 *   <li>{@code @Transactional} — mỗi test tự rollback sau khi chạy, nên ~800 test
 *       case không làm bẩn lẫn nhau và không phụ thuộc thứ tự chạy.</li>
 *   <li>{@code @Sql} — seed chạy MỘT LẦN cho mỗi class thay vì mỗi method: dữ
 *       liệu gốc không đổi vì mỗi method đã rollback. Script tự dọn ở đầu nên
 *       chạy lại nhiều lần vẫn an toàn.</li>
 * </ul>
 *
 * <p>MockMvc được dựng tay thay vì dùng {@code @AutoConfigureMockMvc}: ở Spring
 * Boot 4 annotation đó đã chuyển sang artifact riêng {@code spring-boot-webmvc-test},
 * không còn nằm trong {@code spring-boot-starter-test}. Dựng tay chỉ cần
 * spring-test + spring-security-test vốn đã có sẵn, tránh thêm phụ thuộc mới.
 * {@code springSecurity()} là phần bắt buộc — thiếu nó thì chuỗi filter bảo mật
 * không chạy và mọi test 401/403 đều sai.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql(scripts = "/seed-test.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
public abstract class BaseIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    protected MockMvc mvc;

    @BeforeEach
    void setUpMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }
}
