package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.assignment.SubstituteAssignmentRequest;
import com.g105.prms_backend.model.dto.assignment.UpdateAssignmentRequest;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * Unit test cho {@link AssignmentService} — RM sửa/thay thế phân công đã tạo.
 * Service này KHÔNG validate ngày bắt đầu/kết thúc (khác hẳn các luồng tạo
 * assignment khác như TlTeamService.assign()) — chỉ áp field nào được gửi lên,
 * bỏ qua field null. Test khoá lại đúng hành vi "partial update" này.
 */
@ExtendWith(MockitoExtension.class)
class AssignmentServiceTest {

    @Mock private AssignmentRepository assignmentRepo;
    @Mock private StaffMemberRepository staffRepo;

    private AssignmentService service;

    @BeforeEach
    void setUp() {
        service = new AssignmentService(assignmentRepo, staffRepo);
    }

    private Assignment existingAssignment() {
        return Assignment.builder()
            .assignmentId(1L)
            .startDate(LocalDate.of(2026, 1, 1))
            .endDate(LocalDate.of(2026, 6, 30))
            .allocationPercent(new BigDecimal("50"))
            .build();
    }

    @Nested
    class UpdateAssignment {

        @Test
        void whenNotFound_throwsNotFound() {
            when(assignmentRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateAssignment(1L, new UpdateAssignmentRequest()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

            verify(assignmentRepo, never()).save(any());
        }

        @Test
        void whenOnlyAllocationPercentProvided_keepsExistingDates() {
            // KHÔNG như các luồng tạo assignment khác — service này chỉ áp field được
            // gửi lên, các field null giữ nguyên giá trị cũ (partial update thật sự).
            Assignment existing = existingAssignment();
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(existing));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateAssignmentRequest req = new UpdateAssignmentRequest();
            req.setAllocationPercent(new BigDecimal("80"));
            // startDate, endDate để null

            service.updateAssignment(1L, req);

            assertThat(existing.getAllocationPercent()).isEqualByComparingTo("80");
            assertThat(existing.getStartDate()).isEqualTo(LocalDate.of(2026, 1, 1)); // giữ nguyên
            assertThat(existing.getEndDate()).isEqualTo(LocalDate.of(2026, 6, 30)); // giữ nguyên
        }

        @Test
        void whenAllFieldsProvided_updatesAll() {
            Assignment existing = existingAssignment();
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(existing));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateAssignmentRequest req = new UpdateAssignmentRequest();
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 8, 31));
            req.setAllocationPercent(new BigDecimal("100"));

            service.updateAssignment(1L, req);

            assertThat(existing.getStartDate()).isEqualTo(LocalDate.of(2026, 2, 1));
            assertThat(existing.getEndDate()).isEqualTo(LocalDate.of(2026, 8, 31));
            assertThat(existing.getAllocationPercent()).isEqualByComparingTo("100");
        }

        @Test
        void doesNotValidateEndDateAfterStartDate() {
            // KHÔNG có kiểm tra thứ tự ngày ở service này (khác TlTeamService.assign()
            // và các luồng tạo khác) — gửi ngày kết thúc trước ngày bắt đầu vẫn được
            // chấp nhận. Test khoá lại đúng hành vi thực tế hiện tại (đáng cân nhắc
            // có phải thiếu sót cần bổ sung validate hay không).
            Assignment existing = existingAssignment();
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(existing));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateAssignmentRequest req = new UpdateAssignmentRequest();
            req.setStartDate(LocalDate.of(2026, 6, 1));
            req.setEndDate(LocalDate.of(2026, 1, 1)); // trước startDate

            service.updateAssignment(1L, req); // không ném exception

            assertThat(existing.getEndDate()).isBefore(existing.getStartDate());
        }

        @Test
        void touchesUpdatedAtTimestamp() {
            Assignment existing = existingAssignment();
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(existing));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

            service.updateAssignment(1L, new UpdateAssignmentRequest());

            assertThat(existing.getUpdatedAt()).isNotNull();
        }
    }

    @Nested
    class SubstituteAssignment {

        @Test
        void whenAssignmentNotFound_throwsNotFound() {
            when(assignmentRepo.findById(1L)).thenReturn(Optional.empty());

            SubstituteAssignmentRequest req = new SubstituteAssignmentRequest();
            req.setNewStaffId(10);

            assertThatThrownBy(() -> service.substituteAssignment(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

            verify(staffRepo, never()).findById(any());
        }

        @Test
        void whenNewStaffNotFound_throwsNotFound() {
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(existingAssignment()));
            when(staffRepo.findById(10)).thenReturn(Optional.empty());

            SubstituteAssignmentRequest req = new SubstituteAssignmentRequest();
            req.setNewStaffId(10);

            assertThatThrownBy(() -> service.substituteAssignment(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

            verify(assignmentRepo, never()).save(any());
        }

        @Test
        void whenValid_replacesStaffOnAssignment() {
            Assignment existing = existingAssignment();
            existing.setStaff(StaffMember.builder().staffId(1).fullName("Người cũ").build());
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(existing));
            StaffMember newStaff = StaffMember.builder().staffId(10).fullName("Người mới").build();
            when(staffRepo.findById(10)).thenReturn(Optional.of(newStaff));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

            SubstituteAssignmentRequest req = new SubstituteAssignmentRequest();
            req.setNewStaffId(10);
            req.setReason("Nhân sự cũ nghỉ việc");

            service.substituteAssignment(1L, req);

            assertThat(existing.getStaff().getStaffId()).isEqualTo(10);
            assertThat(existing.getStaff().getFullName()).isEqualTo("Người mới");
        }

        @Test
        void doesNotPersistReasonField_noColumnInDb() {
            // reason tồn tại trong DTO nhưng service KHÔNG dùng tới — không có cột
            // lưu trong DB (giống pattern UpdateResourceRequest.note trước đó).
            Assignment existing = existingAssignment();
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(existing));
            when(staffRepo.findById(10)).thenReturn(Optional.of(
                StaffMember.builder().staffId(10).build()));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

            SubstituteAssignmentRequest req = new SubstituteAssignmentRequest();
            req.setNewStaffId(10);
            req.setReason("Lý do bất kỳ");

            // Không có setter/field reason trên Assignment entity để mà assert —
            // chỉ cần xác nhận service chạy xong không lỗi dù có gửi reason.
            service.substituteAssignment(1L, req);

            verify(assignmentRepo).save(existing);
        }
    }
}
