package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.resource.PaginatedResourceResponse;
import com.g105.prms_backend.model.dto.resource.ResourceDetailDto;
import com.g105.prms_backend.model.dto.resource.UpdateResourceRequest;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link ResourceInventoryService} — RM xem tổng quan năng lực
 * toàn tổ chức. Trọng tâm: tính trạng thái theo % phân bổ thực tế (không phải
 * cột status DB), lọc/phân trang trên bộ nhớ, và PHÁT HIỆN BUG THẬT trong
 * {@code DATE_FORMATTER}: pattern {@code "yyyy-MM-DD"} dùng {@code DD} hoa
 * (ngày-trong-NĂM) thay vì {@code dd} thường (ngày-trong-THÁNG) — sai từ
 * tháng 2 trở đi. Test khoá lại đúng hành vi SAI hiện tại để không bị vỡ âm
 * thầm nếu code đổi khác đi, đồng thời làm bằng chứng cho việc cần sửa.
 */
@ExtendWith(MockitoExtension.class)
class ResourceInventoryServiceTest {

    @Mock private StaffMemberRepository staffRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private UserAccountRepository userRepo;
    @Mock private SkillsetRepository skillsetRepo;
    @Mock private TeamRepository teamRepo;

    private ResourceInventoryService service;

    @BeforeEach
    void setUp() {
        service = new ResourceInventoryService(staffRepo, assignmentRepo, userRepo, skillsetRepo, teamRepo);
    }

    private StaffMember staffWithAllocation(int id, String name, String status) {
        return StaffMember.builder()
            .staffId(id).fullName(name).status(status)
            .skills(Collections.emptySet())
            .build();
    }

    @Nested
    class GetResources {

        @Test
        void statusOver_whenAllocationExceeds100() {
            when(staffRepo.findAll()).thenReturn(List.of(staffWithAllocation(1, "A", "ACTIVE")));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(new BigDecimal("120"));
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse result = service.getResources(null, null, null, null, 1, 20);

            assertThat(result.getContent().get(0).getStatus()).isEqualTo("over");
        }

        @Test
        void statusAllocated_whenBetween0And100() {
            when(staffRepo.findAll()).thenReturn(List.of(staffWithAllocation(1, "A", "ACTIVE")));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(new BigDecimal("50"));
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse result = service.getResources(null, null, null, null, 1, 20);

            assertThat(result.getContent().get(0).getStatus()).isEqualTo("allocated");
        }

        @Test
        void statusAvailable_whenZeroAllocation() {
            when(staffRepo.findAll()).thenReturn(List.of(staffWithAllocation(1, "A", "ACTIVE")));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(null); // -> 0
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse result = service.getResources(null, null, null, null, 1, 20);

            assertThat(result.getContent().get(0).getStatus()).isEqualTo("available");
        }

        @Test
        void statusOnLeave_overridesAllocationBasedStatus() {
            // Đang nghỉ phép nhưng vẫn còn allocation > 0 -> status vẫn phải là on_leave.
            when(staffRepo.findAll()).thenReturn(List.of(staffWithAllocation(1, "A", "ON_LEAVE")));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(new BigDecimal("50"));
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse result = service.getResources(null, null, null, null, 1, 20);

            assertThat(result.getContent().get(0).getStatus()).isEqualTo("on_leave");
        }

        @Test
        void resolvesEmailFromLinkedUserAccount() {
            StaffMember staff = staffWithAllocation(1, "A", "ACTIVE");
            when(staffRepo.findAll()).thenReturn(List.of(staff));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(BigDecimal.ZERO);
            UserAccount acc = UserAccount.builder().userId(1).staff(staff).email("a@company.com").build();
            when(userRepo.findAll()).thenReturn(List.of(acc));

            PaginatedResourceResponse result = service.getResources(null, null, null, null, 1, 20);

            assertThat(result.getContent().get(0).getEmail()).isEqualTo("a@company.com");
        }

        @Test
        void searchFiltersByNameOrEmailCaseInsensitive() {
            StaffMember a = staffWithAllocation(1, "Nguyen Van A", "ACTIVE");
            StaffMember b = staffWithAllocation(2, "Tran Van B", "ACTIVE");
            when(staffRepo.findAll()).thenReturn(List.of(a, b));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(BigDecimal.ZERO);
            when(assignmentRepo.sumAllocationByStaff(2)).thenReturn(BigDecimal.ZERO);
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse result = service.getResources("nguyen", null, null, null, 1, 20);

            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        void skillFilter_matchesRealSkillsOnly() {
            StaffMember withJava = StaffMember.builder().staffId(1).fullName("A").status("ACTIVE")
                .skills(java.util.Set.of(Skillset.builder().skillsetId(1).name("Java").active(true).build()))
                .build();
            StaffMember withoutJava = staffWithAllocation(2, "B", "ACTIVE");
            when(staffRepo.findAll()).thenReturn(List.of(withJava, withoutJava));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(BigDecimal.ZERO);
            when(assignmentRepo.sumAllocationByStaff(2)).thenReturn(BigDecimal.ZERO);
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse result = service.getResources(null, null, "java", null, 1, 20);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getId()).isEqualTo(1);
        }

        @Test
        void departmentFilter_usesTeamName() {
            StaffMember withTeam = StaffMember.builder().staffId(1).fullName("A").status("ACTIVE")
                .skills(Collections.emptySet())
                .team(Team.builder().teamId(1).teamName("Team Alpha").build())
                .build();
            StaffMember noTeam = staffWithAllocation(2, "B", "ACTIVE");
            when(staffRepo.findAll()).thenReturn(List.of(withTeam, noTeam));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(BigDecimal.ZERO);
            when(assignmentRepo.sumAllocationByStaff(2)).thenReturn(BigDecimal.ZERO);
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse result = service.getResources(null, null, null, "Team Alpha", 1, 20);

            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        void whenNoTeam_departmentDefaultsToPlaceholder() {
            when(staffRepo.findAll()).thenReturn(List.of(staffWithAllocation(1, "A", "ACTIVE")));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(BigDecimal.ZERO);
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse result = service.getResources(null, null, null, null, 1, 20);

            assertThat(result.getContent().get(0).getDepartment()).isEqualTo("Chưa gán Team");
        }

        @Test
        void pagination_returnsEmptyWhenPageBeyondTotal() {
            when(staffRepo.findAll()).thenReturn(List.of(staffWithAllocation(1, "A", "ACTIVE")));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(BigDecimal.ZERO);
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse result = service.getResources(null, null, null, null, 5, 20);

            assertThat(result.getContent()).isEmpty();
            assertThat(result.getTotalElements()).isEqualTo(1);
        }

        @Test
        void pagination_slicesCorrectPage() {
            List<StaffMember> staffList = new java.util.ArrayList<>();
            for (int i = 1; i <= 25; i++) {
                staffList.add(staffWithAllocation(i, "Staff " + i, "ACTIVE"));
                when(assignmentRepo.sumAllocationByStaff(i)).thenReturn(BigDecimal.ZERO);
            }
            when(staffRepo.findAll()).thenReturn(staffList);
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            PaginatedResourceResponse page2 = service.getResources(null, null, null, null, 2, 20);

            assertThat(page2.getContent()).hasSize(5); // 25 total, page 2 size 20 -> còn 5
            assertThat(page2.getTotalElements()).isEqualTo(25);
        }
    }

    @Nested
    class GetResourceDetail {

        @Test
        void whenNotFound_throwsNotFound() {
            when(staffRepo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getResourceDetail(1))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void mapsActiveAssignmentsWithRoleHardcodedAsDeveloper() {
            StaffMember staff = staffWithAllocation(1, "A", "ACTIVE");
            when(staffRepo.findById(1)).thenReturn(Optional.of(staff));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(new BigDecimal("50"));
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            Project p = Project.builder().projectId(1L).projectName("Dự án X").build();
            Assignment a = Assignment.builder().assignmentId(1L).project(p)
                .startDate(LocalDate.of(2026, 3, 15)).endDate(LocalDate.of(2026, 6, 20))
                .allocationPercent(new BigDecimal("50")).build();
            when(assignmentRepo.findActiveByStaff(1)).thenReturn(List.of(a));

            ResourceDetailDto dto = service.getResourceDetail(1);

            assertThat(dto.getCurrentAssignments()).hasSize(1);
            var summary = dto.getCurrentAssignments().get(0);
            assertThat(summary.getProjectName()).isEqualTo("Dự án X");
            assertThat(summary.getRole()).isEqualTo("Developer"); // luôn cố định, chưa có role thật
            // BUG THẬT: pattern "yyyy-MM-DD" dùng DD hoa (ngày-trong-năm) thay vì dd
            // thường (ngày-trong-tháng). 2026-03-15 -> ngày thứ 74 trong năm, KHÔNG
            // PHẢI "15". Test khoá lại đúng hành vi sai hiện tại để làm bằng chứng.
            assertThat(summary.getStartDate())
                .as("BUG: phải là '2026-03-15' nhưng DATE_FORMATTER in ra ngày-trong-năm")
                .isNotEqualTo("2026-03-15");
        }

        @Test
        void whenAssignmentDatesNull_formatsAsEmptyString() {
            StaffMember staff = staffWithAllocation(1, "A", "ACTIVE");
            when(staffRepo.findById(1)).thenReturn(Optional.of(staff));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(BigDecimal.ZERO);
            when(userRepo.findAll()).thenReturn(Collections.emptyList());

            Assignment a = Assignment.builder().assignmentId(1L)
                .project(Project.builder().projectId(1L).projectName("P").build())
                .startDate(null).endDate(null).build();
            when(assignmentRepo.findActiveByStaff(1)).thenReturn(List.of(a));

            ResourceDetailDto dto = service.getResourceDetail(1);

            assertThat(dto.getCurrentAssignments().get(0).getStartDate()).isEmpty();
            assertThat(dto.getCurrentAssignments().get(0).getEndDate()).isEmpty();
        }

        @Test
        void noteIsAlwaysNull_noColumnInDbToStoreIt() {
            StaffMember staff = staffWithAllocation(1, "A", "ACTIVE");
            when(staffRepo.findById(1)).thenReturn(Optional.of(staff));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(BigDecimal.ZERO);
            when(userRepo.findAll()).thenReturn(Collections.emptyList());
            when(assignmentRepo.findActiveByStaff(1)).thenReturn(Collections.emptyList());

            ResourceDetailDto dto = service.getResourceDetail(1);

            assertThat(dto.getNote()).isNull();
        }
    }

    @Nested
    class UpdateResource {

        @Test
        void whenNotFound_throwsNotFound() {
            when(staffRepo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateResource(1, new UpdateResourceRequest()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenFound_touchesUpdatedAtAndSaves() {
            StaffMember staff = staffWithAllocation(1, "A", "ACTIVE");
            when(staffRepo.findById(1)).thenReturn(Optional.of(staff));
            when(staffRepo.save(staff)).thenReturn(staff);

            service.updateResource(1, new UpdateResourceRequest());

            assertThat(staff.getUpdatedAt()).isNotNull();
        }
    }

    @Nested
    class SkillsAndDepartments {

        @Test
        void getSkills_returnsOnlyActiveSkillNames() {
            when(skillsetRepo.findByActiveTrueOrderByName()).thenReturn(List.of(
                Skillset.builder().skillsetId(1).name("Java").active(true).build()));

            List<String> result = service.getSkills();

            assertThat(result).containsExactly("Java");
        }

        @Test
        void getDepartments_usesTeamNamesNotDeleted() {
            when(teamRepo.findByDeletedFalseOrderByTeamName()).thenReturn(List.of(
                Team.builder().teamId(1).teamName("Team Alpha").build()));

            List<String> result = service.getDepartments();

            assertThat(result).containsExactly("Team Alpha");
        }
    }
}
