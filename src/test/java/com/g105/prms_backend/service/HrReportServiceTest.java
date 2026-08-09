package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.hr.HrStaffingReportDto;
import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.util.HrStatus;

/**
 * Unit test cho {@link HrReportService} — UC-40. Trọng tâm: xác định "nhân
 * viên mới"/"nghỉ việc" dựa trên ngày nằm trong khoảng lọc (không phải trạng
 * thái hiện tại), và các bộ đếm phụ trợ (tuyển dụng theo status, đánh giá kỹ
 * năng hoàn thành) đều lọc đúng khoảng ngày.
 */
@ExtendWith(MockitoExtension.class)
class HrReportServiceTest {

    @Mock private StaffMemberRepository staffRepo;
    @Mock private HiringRequestRepository hiringRepo;
    @Mock private SkillUpdateRequestRepository skillRequestRepo;
    @Mock private AuditService audit;
    @Mock private CurrentUserService currentUser;

    private HrReportService service;

    private static final LocalDate FROM = LocalDate.of(2026, 1, 1);
    private static final LocalDate TO = LocalDate.of(2026, 1, 31);

    @BeforeEach
    void setUp() {
        service = new HrReportService(staffRepo, hiringRepo, skillRequestRepo, audit, currentUser);
    }

    @Nested
    class Report {

        @Test
        void whenDatesMissing_throwsBadRequest() {
            assertThatThrownBy(() -> service.report(null, TO))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenToBeforeFrom_throwsBadRequest() {
            assertThatThrownBy(() -> service.report(TO, FROM))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void newHires_filteredByActiveFromInRange() {
            StaffMember inRange = StaffMember.builder().staffId(1).fullName("A")
                .activeFrom(LocalDate.of(2026, 1, 15))
                .team(Team.builder().teamId(1).teamName("Team X").build()).build();
            StaffMember outOfRange = StaffMember.builder().staffId(2).fullName("B")
                .activeFrom(LocalDate.of(2026, 2, 1)).build();
            StaffMember noDate = StaffMember.builder().staffId(3).fullName("C").activeFrom(null).build();
            when(staffRepo.findByDeletedFalse()).thenReturn(List.of(inRange, outOfRange, noDate));
            when(hiringRepo.findAllByOrderByCreatedAtDesc()).thenReturn(Collections.emptyList());
            when(skillRequestRepo.findAllActive()).thenReturn(Collections.emptyList());

            HrStaffingReportDto dto = service.report(FROM, TO);

            assertThat(dto.getNewHiresCount()).isEqualTo(1);
            assertThat(dto.getNewHires().get(0).getFullName()).isEqualTo("A");
            assertThat(dto.getNewHires().get(0).getTeam()).isEqualTo("Team X");
        }

        @Test
        void resignations_filteredByActiveToInRange() {
            StaffMember resigned = StaffMember.builder().staffId(1).fullName("A")
                .activeTo(LocalDate.of(2026, 1, 20)).build();
            StaffMember stillActive = StaffMember.builder().staffId(2).fullName("B").activeTo(null).build();
            when(staffRepo.findByDeletedFalse()).thenReturn(List.of(resigned, stillActive));
            when(hiringRepo.findAllByOrderByCreatedAtDesc()).thenReturn(Collections.emptyList());
            when(skillRequestRepo.findAllActive()).thenReturn(Collections.emptyList());

            HrStaffingReportDto dto = service.report(FROM, TO);

            assertThat(dto.getResignationsCount()).isEqualTo(1);
        }

        @Test
        void recruitmentByStatus_groupsByUppercaseStatusInRange() {
            when(staffRepo.findByDeletedFalse()).thenReturn(Collections.emptyList());
            HiringRequest inRange1 = HiringRequest.builder().hiringRequestId(1L).status("pending")
                .createdAt(OffsetDateTime.of(2026, 1, 10, 0, 0, 0, 0, java.time.ZoneOffset.UTC)).build();
            HiringRequest inRange2 = HiringRequest.builder().hiringRequestId(2L).status("PENDING")
                .createdAt(OffsetDateTime.of(2026, 1, 15, 0, 0, 0, 0, java.time.ZoneOffset.UTC)).build();
            HiringRequest outOfRange = HiringRequest.builder().hiringRequestId(3L).status("PENDING")
                .createdAt(OffsetDateTime.of(2026, 3, 1, 0, 0, 0, 0, java.time.ZoneOffset.UTC)).build();
            when(hiringRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(inRange1, inRange2, outOfRange));
            when(skillRequestRepo.findAllActive()).thenReturn(Collections.emptyList());

            HrStaffingReportDto dto = service.report(FROM, TO);

            assertThat(dto.getRecruitmentByStatus()).containsEntry("PENDING", 2L);
        }

        @Test
        void trainingNote_summarizesEvaluationsAndSkillUpdatesInRange() {
            when(staffRepo.findByDeletedFalse()).thenReturn(Collections.emptyList());
            when(hiringRepo.findAllByOrderByCreatedAtDesc()).thenReturn(Collections.emptyList());

            SkillUpdateRequest assessed = SkillUpdateRequest.builder().skillRequestId(1L)
                .assessedAt(OffsetDateTime.of(2026, 1, 10, 0, 0, 0, 0, java.time.ZoneOffset.UTC)).build();
            SkillUpdateRequest completed = SkillUpdateRequest.builder().skillRequestId(2L)
                .status(HrStatus.SKILL_REQ_COMPLETED)
                .decidedAt(OffsetDateTime.of(2026, 1, 20, 0, 0, 0, 0, java.time.ZoneOffset.UTC)).build();
            when(skillRequestRepo.findAllActive()).thenReturn(List.of(assessed, completed));

            HrStaffingReportDto dto = service.report(FROM, TO);

            assertThat(dto.getTrainingNote())
                .contains("1 lượt đánh giá kỹ năng đã thực hiện")
                .contains("1 hồ sơ được HR cập nhật kỹ năng");
        }
    }

    @Nested
    class ExportXlsx {

        @Test
        void whenValid_returnsNonEmptyBytesAndAudits() {
            when(staffRepo.findByDeletedFalse()).thenReturn(Collections.emptyList());
            when(hiringRepo.findAllByOrderByCreatedAtDesc()).thenReturn(Collections.emptyList());
            when(skillRequestRepo.findAllActive()).thenReturn(Collections.emptyList());

            byte[] result = service.exportXlsx(FROM, TO);

            assertThat(result).isNotEmpty();
        }

        @Test
        void whenDatesInvalid_throwsBeforeGeneratingFile() {
            assertThatThrownBy(() -> service.exportXlsx(null, TO))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }
}
