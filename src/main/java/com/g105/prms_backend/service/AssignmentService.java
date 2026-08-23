package com.g105.prms_backend.service;

import java.time.OffsetDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.assignment.SubstituteAssignmentRequest;
import com.g105.prms_backend.model.dto.assignment.UpdateAssignmentRequest;
import com.g105.prms_backend.model.entity.Allocation;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AssignmentService {

    private final AssignmentRepository assignmentRepo;
    private final StaffMemberRepository staffRepo;
    /** Nguồn duy nhất sinh ra phần trăm phân bổ; service này không tự nhân chia. */
    private final EffortCalculationService effortCalc;
    /** Khoá hành động theo Final Decision + tái tính tải sau khi thực thi. */
    private final ConflictService conflictService;

    @Transactional
    public void updateAssignment(Long assignmentId, UpdateAssignmentRequest req) {
        Allocation assignment = assignmentRepo.findById(assignmentId)
            .orElseThrow(() -> new AppException("Không tìm thấy phân công", HttpStatus.NOT_FOUND));

        Integer staffId = assignment.getStaff() != null ? assignment.getStaff().getStaffId() : null;
        // Rule #5: nếu nhân sự có vụ việc đã CHỐT Final Decision, chỉ được thực thi đúng
        // hành động khớp loại đó. "Sửa phân bổ" = EDIT_ALLOCATION. Chặn ở BE, không cho
        // bypass bằng cách gọi thẳng API.
        if (staffId != null) {
            conflictService.assertActionAllowedForStaff(staffId, ResolutionPolicy.ConflictAction.EDIT_ALLOCATION);
        }

        if (req.getStartDate() != null) {
            assignment.setStartDate(req.getStartDate());
        }
        if (req.getEndDate() != null) {
            assignment.setEndDate(req.getEndDate());
        }
        // Quy đổi SAU khi đã áp ngày mới: phần trăm phụ thuộc vào số ngày công của
        // khoảng cuối cùng, tính trước sẽ dùng nhầm khoảng cũ.
        if (req.getPlannedHours() != null) {
            assignment.setAllocationPercent(effortCalc.reservationPercentFromHours(
                    req.getPlannedHours(), assignment.getStartDate(), assignment.getEndDate()));
        }
        assignment.setUpdatedAt(OffsetDateTime.now());
        assignmentRepo.save(assignment);

        // Rule #9: recalc tải theo working day; tự đóng vụ việc nếu đã ≤ ngưỡng, giữ mở nếu vẫn quá tải.
        if (staffId != null) {
            conflictService.revaluateOverAllocation(staffId);
        }
    }

    @Transactional
    public void substituteAssignment(Long assignmentId, SubstituteAssignmentRequest req) {
        Allocation assignment = assignmentRepo.findById(assignmentId)
            .orElseThrow(() -> new AppException("Không tìm thấy phân công", HttpStatus.NOT_FOUND));

        Integer oldStaffId = assignment.getStaff() != null ? assignment.getStaff().getStaffId() : null;
        // Rule #5: "Thay người" = CHANGE_STAFF — phải khớp Final Decision của nhân sự bị ảnh hưởng.
        if (oldStaffId != null) {
            conflictService.assertActionAllowedForStaff(oldStaffId, ResolutionPolicy.ConflictAction.CHANGE_STAFF);
        }

        Staff newStaff = staffRepo.findById(req.getNewStaffId())
            .orElseThrow(() -> new AppException("Không tìm thấy nhân sự thay thế phù hợp", HttpStatus.NOT_FOUND));

        assignment.setStaff(newStaff);
        assignment.setUpdatedAt(OffsetDateTime.now());
        assignmentRepo.save(assignment);

        // Recalc CẢ hai: người cũ (tải giảm → có thể hết xung đột) và người mới (tải có
        // thể tăng → có thể sinh xung đột mới).
        if (oldStaffId != null) {
            conflictService.revaluateOverAllocation(oldStaffId);
        }
        conflictService.revaluateOverAllocation(newStaff.getStaffId());
    }
}
