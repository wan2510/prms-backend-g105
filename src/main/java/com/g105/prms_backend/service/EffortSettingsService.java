package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.model.dto.admin.EffortSettingsDto;
import com.g105.prms_backend.model.dto.admin.SaveEffortSettingsRequest;
import com.g105.prms_backend.model.entity.SystemConfig;
import com.g105.prms_backend.repository.SystemConfigRepository;

import lombok.RequiredArgsConstructor;

/**
 * Nguồn duy nhất cung cấp ba tham số của mô hình tính effort, ưu tiên giá trị ADMIN
 * lưu trong cơ sở dữ liệu và lùi về giá trị mặc định trong {@code application.properties}
 * khi ADMIN chưa chỉnh gì.
 *
 * <h3>Vì sao phải có bộ nhớ đệm</h3>
 * Số giờ chuẩn nằm ở MẪU SỐ của công thức effort, nên nó được hỏi tới trong vòng lặp:
 * dựng bảng tải việc của 50 nhân sự, mỗi người vài task, là vài trăm lần. Đọc thẳng
 * cơ sở dữ liệu mỗi lần sẽ biến một màn hình danh sách thành hàng trăm truy vấn.
 * Giá trị vì thế được giữ trong bộ nhớ và chỉ đọc lại khi ADMIN bấm lưu.
 *
 * <p>Trường đệm khai báo {@code volatile}: luồng web ghi ở {@link #save} còn các
 * luồng khác đọc, không có từ khoá này thì luồng đọc có thể thấy giá trị cũ vô thời hạn.
 *
 * <p><b>Lưu ý khi triển khai nhiều máy chủ:</b> bộ đệm nằm trong bộ nhớ của từng tiến
 * trình, nên đổi cấu hình trên một máy sẽ không tự lan sang máy khác cho tới khi máy
 * đó khởi động lại. Với quy mô một máy chủ như hiện tại thì chưa thành vấn đề; khi
 * chạy nhiều máy cần thay bằng bộ đệm dùng chung hoặc đặt thời hạn hết hiệu lực.
 */
@Service
@RequiredArgsConstructor
public class EffortSettingsService {

    private final SystemConfigRepository repo;

    @Value("${effort.standard-hours-per-day:8}")
    private BigDecimal defaultStandardHours;

    @Value("${conflict.over-allocation-threshold:100}")
    private int defaultThreshold;

    @Value("${effort.planning-horizon-days:90}")
    private int defaultHorizonDays;

    /** Ảnh chụp cấu hình đang hiệu lực; null nghĩa là chưa nạp lần nào. */
    private volatile Snapshot cache;

    private record Snapshot(BigDecimal standardHours, int threshold, int horizonDays, boolean fromDatabase) {}

    private Snapshot snapshot() {
        Snapshot s = cache;
        if (s == null) {
            s = load();
            cache = s;
        }
        return s;
    }

    private Snapshot load() {
        SystemConfig cfg = repo.findTopByOrderByConfigIdAsc().orElse(null);
        // Từng cột được xét riêng: ADMIN có thể mới chỉ đặt số giờ chuẩn mà chưa
        // đụng tới hai tham số kia, phần chưa đặt vẫn phải lùi về mặc định.
        BigDecimal hours = cfg != null ? cfg.getStandardHoursPerDay() : null;
        Integer threshold = cfg != null ? cfg.getOverAllocationThreshold() : null;
        Integer horizon = cfg != null ? cfg.getPlanningHorizonDays() : null;
        return new Snapshot(
                hours != null && hours.signum() > 0 ? hours : defaultStandardHours,
                threshold != null && threshold > 0 ? threshold : defaultThreshold,
                horizon != null && horizon > 0 ? horizon : defaultHorizonDays,
                hours != null || threshold != null || horizon != null);
    }

    /** Số giờ làm việc tiêu chuẩn của một ngày công — mẫu số của công thức effort.
     *  BigDecimal để cho phép giá trị lẻ (vd 8.5, 8.75). */
    public BigDecimal standardHoursPerDay() {
        return snapshot().standardHours();
    }

    /** Ngưỡng coi là quá tải, đơn vị phần trăm mỗi ngày công. */
    public int overAllocationThresholdPercent() {
        return snapshot().threshold();
    }

    /** Độ dài cửa sổ nhìn tới trước khi tính đỉnh tải, đơn vị ngày. */
    public int planningHorizonDays() {
        return snapshot().horizonDays();
    }

    /** Cấu hình đang hiệu lực, kèm giá trị mặc định để ADMIN biết mình đang lệch đâu. */
    public EffortSettingsDto current() {
        Snapshot s = snapshot();
        return new EffortSettingsDto(
                s.standardHours(), s.threshold(), s.horizonDays(),
                defaultStandardHours, defaultThreshold, defaultHorizonDays,
                s.fromDatabase());
    }

    /**
     * Lưu cấu hình mới và làm mới bộ đệm ngay trong cùng lời gọi, để màn hình vừa
     * lưu xong đã đọc được số mới.
     *
     * <p>Ghi vào ĐÚNG dòng cấu hình duy nhất mà phần tích hợp Azure đang dùng; nếu
     * chưa có dòng nào thì tạo mới. Không tạo dòng thứ hai — toàn hệ thống quy ước
     * chỉ đọc dòng có mã nhỏ nhất.
     */
    @Transactional
    public EffortSettingsDto save(SaveEffortSettingsRequest req) {
        SystemConfig cfg = repo.findTopByOrderByConfigIdAsc().orElseGet(SystemConfig::new);
        cfg.setStandardHoursPerDay(req.getStandardHoursPerDay());
        cfg.setOverAllocationThreshold(req.getOverAllocationThreshold());
        cfg.setPlanningHorizonDays(req.getPlanningHorizonDays());
        cfg.setUpdatedBy(currentUsername());
        cfg.setUpdatedAt(OffsetDateTime.now());
        repo.save(cfg);
        cache = load();
        return current();
    }

    /** Buộc đọc lại từ cơ sở dữ liệu ở lần hỏi tiếp theo. */
    public void invalidate() {
        cache = null;
    }

    private String currentUsername() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : null;
    }
}
