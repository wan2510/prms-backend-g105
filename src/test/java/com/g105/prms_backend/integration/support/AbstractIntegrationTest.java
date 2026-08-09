package com.g105.prms_backend.integration.support;

import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Base class cho mọi integration test (*IT.java). Mọi class con chỉ cần
 * extends, không phải khai báo lại container hay bind datasource thủ công —
 * @ServiceConnection tự động bind container MSSQL vào
 * spring.datasource.* lúc runtime.
 *
 * <p>Container dùng chung (static) cho cả class test để không phải khởi động
 * lại SQL Server cho từng @Test, giảm thời gian chạy integrationTest.
 *
 * <p>Yêu cầu: Docker daemon phải chạy được trên máy/CI (xem README mục
 * "Bước 1.2 — Docker cho Testcontainers" trong kế hoạch test).
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
public abstract class AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static MSSQLServerContainer<?> mssqlContainer =
        new MSSQLServerContainer<>("mcr.microsoft.com/mssql/server:2022-latest")
            .acceptLicense();
}
