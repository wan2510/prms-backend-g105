package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Kiểm chứng nền test đã dựng đúng, trước khi viết 759 test case của L2.
 *
 * <p>Ba thứ phải đúng thì mọi test sau mới có nghĩa: seed nạp được, đăng nhập
 * thật hoạt động, và @WithMockUser khớp được với tài khoản trong CSDL.</p>
 */
class SeedSmokeTest extends BaseIntegrationTest {

    @Autowired
    private UserAccountRepository accountRepo;

    /** Seed phải tạo đủ 7 tài khoản đúng tên mà workbook test case dùng. */
    @Test
    void seedTaoDu7TaiKhoanDungTen() {
        for (String u : new String[] { "staff_01", "tl_01", "pm_01", "rm_01",
                                       "hr_01", "director_01", "admin" }) {
            assertThat(accountRepo.findByUsernameAndDeletedFalse(u))
                    .as("thieu tai khoan %s trong seed-test.sql", u)
                    .isPresent();
        }
    }

    /** Mật khẩu trong seed phải dùng được để đăng nhập thật. */
    @Test
    void dangNhapThatVoiTaiKhoanSeed() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"staff_01\",\"password\":\"123456\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.token").isNotEmpty())
           .andExpect(jsonPath("$.role").value("STAFF"));
    }

    /**
     * @WithMockUser chỉ tạo danh tính trong Spring Security; service lại tra CSDL
     * qua CurrentUserService. Test này chứng minh hai bên khớp nhau — nếu username
     * trong seed sai thì đây là chỗ nổ đầu tiên.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    void withMockUserKhopVoiTaiKhoanTrongDb() throws Exception {
        mvc.perform(get("/api/staff/my-assignments"))
           .andExpect(status().isOk());
    }

    /** Phân quyền hoạt động: ADMIN không được xem danh sách đơn nghỉ phép. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void phanQuyenChanDungRole() throws Exception {
        mvc.perform(get("/api/leave-requests"))
           .andExpect(status().isForbidden());
    }
}
