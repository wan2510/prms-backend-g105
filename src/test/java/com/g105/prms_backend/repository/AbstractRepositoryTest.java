package com.g105.prms_backend.repository;

import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Lớp gốc dùng chung cho MỌI repository test (10 repository có {@code @Query}
 * tuỳ biến). Kết nối vào SQL Server Express cài LOCAL trên máy dev
 * ({@code localhost\SQLEXPRESS}) — KHÔNG dùng Testcontainers/Docker.
 *
 * <p><b>Vì sao đổi từ Testcontainers sang SQL Server Express local:</b> Docker
 * Desktop trên Windows chạy qua WSL2 -- ảo hoá 2 lớp (Windows -> WSL2 Linux ->
 * container), khá nặng trên máy cấu hình RAM hạn chế (từng gặp
 * {@code SQLTransientConnectionException}/container treo liên tục khi chạy
 * full suite). SQL Server Express cài trực tiếp trên Windows loại bỏ hoàn
 * toàn lớp ảo hoá đó, nhẹ hơn nhiều, nhưng vẫn là SQL Server thật 100% -- giữ
 * nguyên khả năng phát hiện lệch schema (đã tìm được nhiều lỗi thật qua cách
 * làm này, xem {@code fix_schema_gaps.sql}).
 *
 * <p><b>Schema KHÔNG còn được nạp tự động qua code Java nữa</b> -- phải nạp
 * SẴN 1 LẦN THỦ CÔNG bằng sqlcmd/SSMS trước khi chạy test (xem README):
 * <ol>
 *   <li>{@code db/PRMS_Database.sql}</li>
 *   <li>{@code db/PRMS_Additional_Tables.sql}</li>
 *   <li>{@code fix_schema_gaps.sql} (bổ sung các cột/bảng lệch đã phát hiện)</li>
 * </ol>
 *
 * <p><b>Lưu ý về dữ liệu test giữa các lần chạy:</b> khác với Testcontainers
 * (container mới hoàn toàn mỗi lần chạy, dữ liệu tự mất theo), database local
 * này TỒN TẠI XUYÊN SUỐT nhiều lần chạy. {@code @DataJpaTest} vẫn tự động
 * rollback transaction sau MỖI test method như bình thường nên dữ liệu vẫn
 * sạch giữa các test -- CHỈ rủi ro nếu JVM bị kill cứng (mất điện, Ctrl+C giữa
 * chừng lúc đang ghi DB) để lại dữ liệu rác vĩnh viễn; nếu nghi ngờ, chạy lại
 * {@code fix_schema_gaps.sql} hoặc xoá/tạo lại database {@code PRMS_DB} từ
 * đầu để làm sạch hoàn toàn.
 */
@ExtendWith(SpringExtension.class)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
public abstract class AbstractRepositoryTest {

    @Autowired protected TestEntityManager em;
}
