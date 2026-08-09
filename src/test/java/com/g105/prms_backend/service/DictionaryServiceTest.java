package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.g105.prms_backend.model.dto.admin.DictionaryItemDto;
import com.g105.prms_backend.model.dto.admin.DictionaryRequest;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.ProjectType;
import com.g105.prms_backend.model.entity.ReportType;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.ProjectTypeRepository;
import com.g105.prms_backend.repository.ReportTypeRepository;
import com.g105.prms_backend.repository.SkillsetRepository;

/**
 * Unit test cho {@link DictionaryService} — CRUD dùng chung cho 5 loại danh
 * mục (JobPosition, Skillset, JobLevel, ProjectType, ReportType). 4/5 loại
 * dùng đúng 1 pattern lặp lại (toggle active); riêng {@code JobLevel} khác
 * hẳn: KHÔNG có toggle (chỉ xoá mềm một chiều qua {@code deleteJobLevel}), và
 * danh sách sắp theo {@code sortOrder} thay vì tên. Test đủ sâu cho
 * JobPosition/Skillset làm mẫu đại diện, còn ProjectType/ReportType chỉ test
 * nhanh phần trùng code (rủi ro cao nhất, lặp lại y hệt ở cả 5 loại).
 */
@ExtendWith(MockitoExtension.class)
class DictionaryServiceTest {

    @Mock private JobPositionRepository jobPositionRepo;
    @Mock private SkillsetRepository skillsetRepo;
    @Mock private JobLevelRepository jobLevelRepo;
    @Mock private ProjectTypeRepository projectTypeRepo;
    @Mock private ReportTypeRepository reportTypeRepo;

    private DictionaryService service;

    @BeforeEach
    void setUp() {
        service = new DictionaryService(jobPositionRepo, skillsetRepo, jobLevelRepo, projectTypeRepo, reportTypeRepo);
    }

    private DictionaryRequest req(String code, String name) {
        DictionaryRequest r = new DictionaryRequest();
        r.setCode(code);
        r.setName(name);
        r.setDescription("Mô tả");
        return r;
    }

    @Nested
    class JobPositionCrud {

        @Test
        void getAll_mapsFieldsCorrectly() {
            JobPosition p = JobPosition.builder().jobPositionId(1).code("DEV").name("Developer")
                .description("Lập trình viên").active(true).build();
            when(jobPositionRepo.findByActiveTrueOrderByName()).thenReturn(List.of(p));

            List<DictionaryItemDto> result = service.getJobPositions();

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getCode()).isEqualTo("DEV");
        }

        @Test
        void create_whenCodeAlreadyExists_throwsConflict() {
            when(jobPositionRepo.existsByCode("DEV")).thenReturn(true);

            assertThatThrownBy(() -> service.createJobPosition(req("DEV", "Developer")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(jobPositionRepo, never()).save(any());
        }

        @Test
        void create_whenValid_setsActiveTrueViaPrePersist() {
            when(jobPositionRepo.existsByCode("DEV")).thenReturn(false);
            when(jobPositionRepo.save(any(JobPosition.class))).thenAnswer(inv -> inv.getArgument(0));

            DictionaryItemDto dto = service.createJobPosition(req("DEV", "Developer"));

            assertThat(dto.getActive()).isTrue();
            assertThat(dto.getCode()).isEqualTo("DEV");
        }

        @Test
        void update_whenNotFound_throwsNotFound() {
            when(jobPositionRepo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateJobPosition(1, req("DEV", "Developer")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void update_doesNotAllowChangingCode() {
            // updateJobPosition() chỉ set name/description, KHÔNG đụng tới code.
            JobPosition existing = JobPosition.builder().jobPositionId(1).code("DEV").name("Cũ").active(true).build();
            when(jobPositionRepo.findById(1)).thenReturn(Optional.of(existing));
            when(jobPositionRepo.save(any(JobPosition.class))).thenAnswer(inv -> inv.getArgument(0));

            DictionaryRequest r = req("SHOULD_NOT_APPLY", "Tên mới");
            DictionaryItemDto dto = service.updateJobPosition(1, r);

            assertThat(dto.getCode()).isEqualTo("DEV"); // giữ nguyên code cũ
            assertThat(dto.getName()).isEqualTo("Tên mới");
        }

        @Test
        void toggle_flipsActiveState() {
            JobPosition active = JobPosition.builder().jobPositionId(1).active(true).build();
            when(jobPositionRepo.findById(1)).thenReturn(Optional.of(active));
            when(jobPositionRepo.save(any(JobPosition.class))).thenAnswer(inv -> inv.getArgument(0));

            service.toggleJobPosition(1);

            assertThat(active.isActive()).isFalse();

            // Gọi lần 2 phải bật lại (toggle 2 chiều, khác JobLevel).
            service.toggleJobPosition(1);
            assertThat(active.isActive()).isTrue();
        }

        @Test
        void toggle_whenNotFound_throwsNotFound() {
            when(jobPositionRepo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.toggleJobPosition(1))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class SkillsetCrud {

        @Test
        void create_whenCodeAlreadyExists_throwsConflict() {
            when(skillsetRepo.existsByCode("JAVA")).thenReturn(true);

            assertThatThrownBy(() -> service.createSkillset(req("JAVA", "Java")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void create_whenValid_returnsActiveDto() {
            when(skillsetRepo.existsByCode("JAVA")).thenReturn(false);
            when(skillsetRepo.save(any(Skillset.class))).thenAnswer(inv -> inv.getArgument(0));

            DictionaryItemDto dto = service.createSkillset(req("JAVA", "Java"));

            assertThat(dto.getActive()).isTrue();
        }

        @Test
        void toggle_whenNotFound_throwsNotFound() {
            when(skillsetRepo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.toggleSkillset(1))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class JobLevelCrud {

        @Test
        void getAll_sortsBySortOrderAndFiltersInactiveInMemory() {
            // KHÁC 4 loại kia: dùng findAllByOrderBySortOrderAsc() + filter thủ công,
            // không phải findByActiveTrueOrderByName() từ query.
            JobLevel active = JobLevel.builder().jobLevelId(1).name("Junior").sortOrder(1).active(true).build();
            JobLevel inactive = JobLevel.builder().jobLevelId(2).name("Deprecated").sortOrder(2).active(false).build();
            when(jobLevelRepo.findAllByOrderBySortOrderAsc()).thenReturn(List.of(active, inactive));

            List<DictionaryItemDto> result = service.getJobLevels();

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getId()).isEqualTo(1);
        }

        @Test
        void create_whenSortOrderMissing_defaultsToZero() {
            when(jobLevelRepo.existsByCode("JR")).thenReturn(false);
            when(jobLevelRepo.save(any(JobLevel.class))).thenAnswer(inv -> inv.getArgument(0));

            DictionaryRequest r = req("JR", "Junior");
            r.setSortOrder(null);

            DictionaryItemDto dto = service.createJobLevel(r);

            assertThat(dto.getSortOrder()).isEqualTo(0);
        }

        @Test
        void create_whenSortOrderProvided_usesIt() {
            when(jobLevelRepo.existsByCode("SR")).thenReturn(false);
            when(jobLevelRepo.save(any(JobLevel.class))).thenAnswer(inv -> inv.getArgument(0));

            DictionaryRequest r = req("SR", "Senior");
            r.setSortOrder(5);

            DictionaryItemDto dto = service.createJobLevel(r);

            assertThat(dto.getSortOrder()).isEqualTo(5);
        }

        @Test
        void update_whenSortOrderNull_keepsExisting() {
            JobLevel existing = JobLevel.builder().jobLevelId(1).code("JR").name("Junior").sortOrder(3).active(true).build();
            when(jobLevelRepo.findById(1)).thenReturn(Optional.of(existing));
            when(jobLevelRepo.save(any(JobLevel.class))).thenAnswer(inv -> inv.getArgument(0));

            DictionaryRequest r = req("JR", "Junior Dev");
            r.setSortOrder(null); // không gửi -> giữ nguyên

            DictionaryItemDto dto = service.updateJobLevel(1, r);

            assertThat(dto.getSortOrder()).isEqualTo(3);
        }

        @Test
        void delete_isOneWayOnlySetsInactive_noToggleBack() {
            // Khác toggleXxx() của 4 loại kia: deleteJobLevel() luôn set active=false,
            // KHÔNG đảo ngược nếu gọi lại nhiều lần.
            JobLevel level = JobLevel.builder().jobLevelId(1).active(true).build();
            when(jobLevelRepo.findById(1)).thenReturn(Optional.of(level));
            when(jobLevelRepo.save(any(JobLevel.class))).thenAnswer(inv -> inv.getArgument(0));

            service.deleteJobLevel(1);
            assertThat(level.isActive()).isFalse();

            service.deleteJobLevel(1); // gọi lại lần 2
            assertThat(level.isActive()).isFalse(); // vẫn false, không bật lại
        }

        @Test
        void delete_whenNotFound_throwsNotFound() {
            when(jobLevelRepo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.deleteJobLevel(1))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class ProjectTypeCrud {

        @Test
        void create_whenCodeAlreadyExists_throwsConflict() {
            when(projectTypeRepo.existsByCode("FIXED")).thenReturn(true);

            assertThatThrownBy(() -> service.createProjectType(req("FIXED", "Fixed Price")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void toggle_whenNotFound_throwsNotFound() {
            when(projectTypeRepo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.toggleProjectType(1))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void getAll_returnsMappedList() {
            when(projectTypeRepo.findByActiveTrueOrderByName()).thenReturn(List.of(
                ProjectType.builder().projectTypeId(1).code("FIXED").name("Fixed Price").active(true).build()));

            List<DictionaryItemDto> result = service.getProjectTypes();

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class ReportTypeCrud {

        @Test
        void create_whenCodeAlreadyExists_throwsConflict() {
            when(reportTypeRepo.existsByCode("MONTHLY")).thenReturn(true);

            assertThatThrownBy(() -> service.createReportType(req("MONTHLY", "Monthly")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void update_whenNotFound_throwsNotFound() {
            when(reportTypeRepo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateReportType(1, req("MONTHLY", "Monthly")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void toggle_flipsActiveState() {
            ReportType rt = ReportType.builder().reportTypeId(1).active(true).build();
            when(reportTypeRepo.findById(1)).thenReturn(Optional.of(rt));
            when(reportTypeRepo.save(any(ReportType.class))).thenAnswer(inv -> inv.getArgument(0));

            service.toggleReportType(1);

            assertThat(rt.isActive()).isFalse();
        }

        @Test
        void getAll_whenNoneActive_returnsEmptyList() {
            when(reportTypeRepo.findByActiveTrueOrderByName()).thenReturn(Collections.emptyList());

            List<DictionaryItemDto> result = service.getReportTypes();

            assertThat(result).isEmpty();
        }
    }
}
