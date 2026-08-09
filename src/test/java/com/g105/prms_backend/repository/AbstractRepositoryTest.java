package com.g105.prms_backend.repository;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Lớp gốc dùng chung cho MỌI repository test (10 repository có {@code @Query}
 * tuỳ biến). Đặt logic phức tạp — dựng container MSSQL + nạp schema thật — ở
 * đúng 1 chỗ, tránh lặp lại 10 lần.
 *
 * <p><b>Vì sao KHÔNG dùng {@code spring.jpa.hibernate.ddl-auto=update/create}
 * như bình thường:</b> đã thử cả 2 chế độ và đều gặp lỗi thật — Hibernate xử
 * lý khoá ngoại VÒNG TRÒN giữa {@code department} và {@code staff}
 * ({@code department.leader_staff_id -> staff.staff_id} và
 * {@code staff.department_id -> department.department_id}) không đúng: nó cố
 * tạo bảng {@code department} kèm luôn ràng buộc khoá ngoại trỏ tới
 * {@code staff} trong khi bảng {@code staff} chưa tồn tại, khiến câu
 * {@code CREATE TABLE department} thất bại — Hibernate chỉ log cảnh báo
 * (không dừng hẳn ứng dụng) nên lỗi chỉ lộ ra khi có INSERT/SELECT thật vào
 * bảng đó.
 *
 * <p><b>Cách khắc phục:</b> tắt hẳn ddl-auto ({@code spring.jpa.hibernate.ddl-
 * auto=none}, xem application-test.properties) và nạp trực tiếp schema THẬT
 * của dự án ({@code db/PRMS_Database.sql} + {@code db/PRMS_Additional_Tables.
 * sql}, đã gộp lại và cắt bỏ phần {@code CREATE DATABASE}/{@code USE} ở đầu
 * vì Testcontainers đã tự cấp sẵn 1 database dùng được) — file gộp đặt ở
 * {@code src/test/resources/db/test-schema.sql}.
 *
 * <p>Script gốc dùng dấu phân tách batch {@code GO} (quy ước riêng của
 * sqlcmd/SSMS), JDBC thường KHÔNG hiểu được cú pháp này trong 1 lần gọi
 * {@code Statement.execute()} — nên phải tự tách theo từng dòng {@code GO}
 * và chạy riêng từng batch, thay vì dùng {@code MSSQLServerContainer.
 * withInitScript(...)} (không tin cậy với script có GO).
 */
@ExtendWith(SpringExtension.class)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Testcontainers
public abstract class AbstractRepositoryTest {

    @Container
    @ServiceConnection
    static MSSQLServerContainer<?> mssql = new MSSQLServerContainer<>(
        "mcr.microsoft.com/mssql/server:2022-latest").acceptLicense();

    @Autowired protected TestEntityManager em;

    /**
     * Cờ chặn nạp schema lại nhiều lần. QUAN TRỌNG: {@code @BeforeAll} chạy 1
     * lần cho MỖI class con kế thừa lớp này (ConflictCaseRepositoryTest,
     * AllocationRequestRepositoryTest...), nhưng container {@code mssql} lại
     * là field static DÙNG CHUNG giữa mọi class con — nếu không chặn, class
     * con thứ 2 trở đi sẽ cố {@code CREATE TABLE} lần nữa lên bảng đã tồn tại
     * từ class con đầu tiên, gây lỗi trùng.
     */
    private static boolean schemaLoaded = false;

    @BeforeAll
    static synchronized void loadRealSchema() throws Exception {
        if (schemaLoaded) return;

        String script = readResource("/db/test-schema.sql");
        String[] batches = script.split("(?im)^\\s*GO\\s*$");

        try (Connection conn = DriverManager.getConnection(
                mssql.getJdbcUrl(), mssql.getUsername(), mssql.getPassword());
             Statement stmt = conn.createStatement()) {
            for (String batch : batches) {
                String trimmed = batch.trim();
                if (trimmed.isEmpty()) continue;
                stmt.execute(trimmed);
            }
        }
        schemaLoaded = true;
    }

    private static String readResource(String path) throws IOException {
        try (InputStream in = AbstractRepositoryTest.class.getResourceAsStream(path)) {
            if (in == null) throw new IOException("Không tìm thấy resource: " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
