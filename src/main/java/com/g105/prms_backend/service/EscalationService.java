package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.escalation.CreateEscalationRequest;
import com.g105.prms_backend.model.dto.escalation.DirectorDecisionRequest;
import com.g105.prms_backend.model.dto.escalation.EscalationDto;
import com.g105.prms_backend.model.dto.escalation.ImplementRequest;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.Conflict;
import com.g105.prms_backend.model.entity.EscalationCase;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.EscalationCaseRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

/** Director escalation workflow, backed by its own `escalation_case` table
 *  (separate from `conflict_case`, per current DB schema). */
@Service
@RequiredArgsConstructor
public class EscalationService {

    private final EscalationCaseRepository escalationRepo;
    private final ConflictCaseRepository conflictRepo;
    private final AssignmentRepository assignmentRepo;
    private final UserAccountRepository userRepo;
    private final AuditLogRepository auditLogRepo;
    /** Ghi Final Decision (dùng chung logic) + tái tính tải khi đóng escalation. */
    private final ConflictService conflictService;
    private final EffortCalculationService effortCalc;

    private Account currentAccount() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new AppException("Không tìm thấy tài khoản người dùng", HttpStatus.UNAUTHORIZED));
    }

    private Staff currentStaff() {
        return currentAccount().getStaff();
    }

    private List<String> involvedProjects(Integer staffId) {
        return assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> a.getProject().getProjectName())
            .distinct().collect(Collectors.toList());
    }

    private void audit(String action, EscalationCase e, String oldValue, String newValue) {
        auditLogRepo.save(AuditLog.builder()
            .actorAccount(currentAccount())
            .entityType("EscalationCase")
            .entityId(String.valueOf(e.getEscalationCaseId()))
            .action(action)
            .oldValue(oldValue)
            .newValue(newValue)
            .build());
    }

    private EscalationDto toDto(EscalationCase e) {
        Conflict c = e.getConflictCase();
        return EscalationDto.builder()
            .escalationId(e.getEscalationCaseId())
            .conflictCaseId(c.getConflictCaseId())
            .affectedStaffName(c.getStaff().getFullName())
            .submittedByName(e.getCreatedByRm() != null ? e.getCreatedByRm().getFullName() : null)
            .involvedProjects(involvedProjects(c.getStaff().getStaffId()))
            .finalAnalysis(e.getFinalAnalysis())
            .recommendedOption(e.getRecommendedOption())
            .conflictDescription(c.getDescription())
            .directorDecision(e.getDirectorDecision())
            .createdAt(e.getCreatedAt())
            .decidedAt(e.getDecisionAt())
            .status(e.getStatus())
            .build();
    }

    @Transactional
    public EscalationDto escalate(CreateEscalationRequest req) {
        var c = conflictRepo.findById(req.getConflictCaseId())
            .orElseThrow(() -> new AppException("Không tìm thấy vụ việc xung đột", HttpStatus.NOT_FOUND));
        if (!"RAISING".equals(c.getStatus())) {
            c.setStatus("RAISING");
            c.setUpdatedAt(OffsetDateTime.now());
            conflictRepo.save(c);
        }

        EscalationCase e = EscalationCase.builder()
            .conflictCase(c)
            .createdByRm(currentStaff())
            .recommendedOption(req.getRecommendedOption())
            .finalAnalysis(req.getFinalAnalysis())
            .status("PENDING")
            .build();
        var saved = escalationRepo.save(e);

        audit("ESCALATE", saved, null, "{\"recommendedOption\":\"" + req.getRecommendedOption() + "\"}");
        return toDto(saved);
    }

    /**
     * RM sửa lại phân tích / phương án đề xuất khi Director CHƯA quyết. Sau khi có
     * quyết định thì khoá hẳn — GBR-05 đã cấm sửa quyết định, nên cũng không được
     * sửa ngầm cái mà Director đã dựa vào để quyết.
     */
    @Transactional
    public EscalationDto update(Long id, CreateEscalationRequest req) {
        var e = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));

        if (e.getDirectorDecision() != null) {
            throw new AppException(
                "Director đã ra quyết định — không sửa được nội dung escalation nữa (GBR-05)",
                HttpStatus.CONFLICT);
        }
        Staff me = currentStaff();
        if (e.getCreatedByRm() == null
                || !e.getCreatedByRm().getStaffId().equals(me.getStaffId())) {
            throw new AppException("Bạn chỉ sửa được escalation do chính mình gửi",
                HttpStatus.FORBIDDEN);
        }
        // Dùng lại CreateEscalationRequest nên body vẫn mang conflictCaseId. Đổi
        // conflict thì phải tạo escalation mới — báo lỗi rõ thay vì bỏ qua âm thầm.
        if (req.getConflictCaseId() != null
                && !req.getConflictCaseId().equals(e.getConflictCase().getConflictCaseId())) {
            throw new AppException(
                "Không đổi được conflict của escalation đã gửi — hãy tạo escalation mới.",
                HttpStatus.BAD_REQUEST);
        }

        e.setRecommendedOption(req.getRecommendedOption());
        e.setFinalAnalysis(req.getFinalAnalysis());
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = escalationRepo.save(e);

        audit("UPDATE", saved, null,
            "{\"recommendedOption\":\"" + req.getRecommendedOption().replace("\"", "'") + "\"}");
        return toDto(saved);
    }

    public List<EscalationDto> list(String status) {
        List<EscalationCase> cases = (status != null && !status.isBlank())
            ? escalationRepo.findByStatusOrderByCreatedAtDesc(status)
            : escalationRepo.findAllByOrderByCreatedAtDesc();
        return cases.stream().map(this::toDto).collect(Collectors.toList());
    }

    public EscalationDto detail(Long id) {
        return toDto(escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND)));
    }

    @Transactional
    public EscalationDto recordDirectorDecision(Long id, DirectorDecisionRequest req) {
        var e = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));
        if (e.getDirectorDecision() != null)
            throw new AppException("Quyết định đã được ghi nhận và không thể thay đổi (GBR-05)", HttpStatus.CONFLICT);

        // BF-06 (step 7): Director bỏ phiếu ĐỒNG Ý phương án khuyến nghị của RM,
        // HOẶC tự ra phán quyết mới bằng văn bản.
        String decisionText;
        if (req.isApproveRecommended()) {
            String rec = e.getRecommendedOption();
            if (rec == null || rec.isBlank())
                throw new AppException("Vụ việc chưa có phương án khuyến nghị để bỏ phiếu đồng ý.", HttpStatus.BAD_REQUEST);
            decisionText = "[ĐỒNG Ý PHƯƠNG ÁN KHUYẾN NGHỊ] " + rec;
        } else {
            if (req.getDecisionText() == null || req.getDecisionText().isBlank())
                throw new AppException("Nhập nội dung phán quyết, hoặc chọn đồng ý phương án khuyến nghị.", HttpStatus.BAD_REQUEST);
            decisionText = req.getDecisionText().trim();
        }

        // CASE B — Final Decision phải là một Resolution Type (giống Case A) để khoá
        // hành động thống nhất. Ưu tiên type Director chọn; nếu đồng ý phương án khuyến
        // nghị và recommendedOption vốn là một type hợp lệ thì dùng luôn.
        String type = req.getResolutionType() != null ? req.getResolutionType().trim().toUpperCase() : null;
        if (!ResolutionPolicy.isValidResolutionType(type)
                && req.isApproveRecommended()
                && ResolutionPolicy.isValidResolutionType(e.getRecommendedOption())) {
            type = e.getRecommendedOption().trim().toUpperCase();
        }
        if (!ResolutionPolicy.isValidResolutionType(type)) {
            throw new AppException(
                "Cần chọn loại phương án (Resolution Type) cho quyết định để hệ thống khoá đúng hành động xử lý.",
                HttpStatus.BAD_REQUEST);
        }

        e.setDirectorDecision(decisionText);
        e.setDecisionAt(OffsetDateTime.now());
        // Quyết định của Director là CUỐI CÙNG → đóng luôn hồ sơ escalation, không cần
        // bước RM thực thi riêng nữa.
        e.setStatus("CLOSED");
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = escalationRepo.save(e);

        // Hội tụ về CÙNG Final Decision model: ghi type Director đã quyết lên conflict
        // (nguồn DIRECTOR). applyFinalDecision đồng thời cập nhật "Nhận định của RM" =
        // "[Phương án cuối] Director quyết định: <phương án>" để mọi role liên quan thấy.
        Conflict c = saved.getConflictCase();
        conflictService.applyFinalDecision(c, type, "DIRECTOR", currentStaff(), decisionText);
        // KHÔNG đóng vụ việc xung đột ở đây. Director chỉ CHỐT HƯỚNG XỬ LÝ (Final
        // Decision) — việc thực thi (thay người / điều chỉnh % / điều chỉnh timeline)
        // vẫn thuộc về RM. Trả conflict về trạng thái ANALYSING (đang xử lý) với
        // finalDecisionType đã khoá: RM sửa trực tiếp trên CHÍNH vụ việc này, và khi
        // tải thực tế về ≤ ngưỡng thì revaluateOverAllocation TỰ ĐÓNG vụ việc.
        //
        // Vì sao KHÔNG set CLOSED: nhân sự vẫn đang quá tải tại thời điểm Director chốt
        // (phân bổ chưa được sửa). Nếu đóng ngay, lần rescan over-allocation kế tiếp sẽ
        // không thấy vụ việc MỞ nào nên đẻ ra một conflict MỚI cho cùng nhân sự — đúng
        // bug #12 → #13. ANALYSING được checkAndCreateConflictCase coi là "đang mở" nên
        // chặn được việc nhân bản.
        c.setStatus("ANALYSING");
        c.setUpdatedAt(OffsetDateTime.now());
        conflictRepo.save(c);

        audit("APPROVE", saved, null,
            "{\"directorDecision\":\"" + decisionText.replace("\"", "'") + "\",\"finalDecisionType\":\"" + type + "\"}");
        return toDto(saved);
    }

    @Transactional
    public EscalationDto implementDecision(Long id, ImplementRequest req) {
        var e = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));
        if (e.getDirectorDecision() == null)
            throw new AppException("Director chưa ra quyết định cho vụ việc này", HttpStatus.BAD_REQUEST);

        Conflict c = e.getConflictCase();
        Integer sid = c.getStaff().getStaffId();
        // Rule #9: tái tính tải theo working day (T7/CN không tính); tự đóng nếu đã hết quá tải.
        conflictService.revaluateOverAllocation(sid);
        Conflict fresh = conflictRepo.findById(c.getConflictCaseId()).orElse(c);
        // KHÔNG giả vờ resolve: xung đột quá tải mà tải vẫn vượt ngưỡng thì chưa cho đóng.
        // Ngoại lệ: nhân viên cốt lõi được phép vượt trần → không chặn đóng vì lý do quá tải.
        if ("OVER_ALLOCATION".equals(fresh.getConflictType())
                && !"CLOSED".equals(fresh.getStatus())
                && effortCalc.isOverAllocated(fresh.getStaff(), effortCalc.peakForConflictFromToday(sid))) {
            throw new AppException(
                "Tải vẫn vượt ngưỡng trên ít nhất một ngày làm việc — hãy thực thi phương án đã chốt "
                    + "(sửa phân bổ / thay người) cho tới khi hết quá tải trước khi đóng vụ việc.",
                HttpStatus.CONFLICT);
        }

        String oldStatus = e.getStatus();
        e.setDecisionRationale(req.getImplementationNotes());
        e.setStatus("CLOSED");
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = escalationRepo.save(e);

        // Đóng conflict nếu recalc chưa tự đóng (vd loại không phải OVER_ALLOCATION).
        if (!"CLOSED".equals(fresh.getStatus())) {
            fresh.setStatus("CLOSED");
            fresh.setUpdatedAt(OffsetDateTime.now());
            conflictRepo.save(fresh);
        }

        audit("UPDATE", saved,
            "{\"status\":\"" + oldStatus + "\"}",
            "{\"status\":\"CLOSED\",\"implementationNotes\":\"" + req.getImplementationNotes().replace("\"", "'") + "\"}");
        return toDto(saved);
    }
}
