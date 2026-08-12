package com.g105.prms_backend;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Test khởi động cơ bản, chạy trên profile "test" (PRMS_DB_TEST).
 *
 * <p>Ngoài việc nạp được context, hai kiểm tra dưới đây là chốt chặn cho toàn bộ
 * bộ integration test: nếu chạy nhầm vào PRMS_DB thì ddl-auto=create-drop sẽ xoá
 * sạch dữ liệu đang làm việc, và nếu collation không phải Vietnamese thì kết quả
 * so sánh chuỗi tiếng Việt sẽ khác production.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class PrmsBackendApplicationTests {

	@Autowired
	private DataSource dataSource;

	@Test
	void contextLoads() {
	}

	/** Chặn thảm hoạ: test phải chạy trên PRMS_DB_TEST, không bao giờ trên PRMS_DB. */
	@Test
	void chayDungTrenDatabaseTest() throws Exception {
		try (Connection c = dataSource.getConnection();
			 Statement st = c.createStatement();
			 ResultSet rs = st.executeQuery("SELECT DB_NAME()")) {
			rs.next();
			assertThat(rs.getString(1)).isEqualTo("PRMS_DB_TEST");
		}
	}

	/** Collation phải khớp production, nếu không test tiếng Việt không còn giá trị. */
	@Test
	void collationKhopVoiProduction() throws Exception {
		try (Connection c = dataSource.getConnection();
			 Statement st = c.createStatement();
			 ResultSet rs = st.executeQuery(
					 "SELECT CONVERT(varchar(64), DATABASEPROPERTYEX(DB_NAME(),'Collation'))")) {
			rs.next();
			assertThat(rs.getString(1)).isEqualTo("Vietnamese_CI_AS");
		}
	}
}
