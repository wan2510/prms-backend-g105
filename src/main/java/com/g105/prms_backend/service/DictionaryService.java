package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class DictionaryService {

    private final JobPositionRepository jobPositionRepo;
    private final SkillsetRepository skillsetRepo;
    private final JobLevelRepository jobLevelRepo;
    private final ProjectTypeRepository projectTypeRepo;
    private final ReportTypeRepository reportTypeRepo;

    // ── JobPosition ──────────────────────────────────────

    public List<DictionaryItemDto> getJobPositions() {
        return jobPositionRepo.findByActiveTrueOrderByName().stream()
            .map(e -> DictionaryItemDto.builder()
                .id(e.getJobPositionId()).code(e.getCode()).name(e.getName())
                .description(e.getDescription()).active(e.isActive())
                .createdAt(e.getCreatedAt()).updatedAt(e.getUpdatedAt()).build())
            .collect(Collectors.toList());
    }

    @Transactional
    public DictionaryItemDto createJobPosition(DictionaryRequest req) {
        if (jobPositionRepo.existsByCode(req.getCode()))
            throw new AppException("Code already exists: " + req.getCode(), HttpStatus.CONFLICT);
        var e = JobPosition.builder()
            .code(req.getCode()).name(req.getName()).description(req.getDescription()).build();
        e.prePersist();
        var saved = jobPositionRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getJobPositionId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).active(saved.isActive())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public DictionaryItemDto updateJobPosition(Integer id, DictionaryRequest req) {
        var e = jobPositionRepo.findById(id)
            .orElseThrow(() -> new AppException("JobPosition not found", HttpStatus.NOT_FOUND));
        e.setName(req.getName()); e.setDescription(req.getDescription());
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = jobPositionRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getJobPositionId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).active(saved.isActive())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public void toggleJobPosition(Integer id) {
        var e = jobPositionRepo.findById(id)
            .orElseThrow(() -> new AppException("JobPosition not found", HttpStatus.NOT_FOUND));
        e.setActive(!e.isActive()); e.setUpdatedAt(OffsetDateTime.now());
        jobPositionRepo.save(e);
    }

    // ── Skillset ─────────────────────────────────────────

    public List<DictionaryItemDto> getSkillsets() {
        return skillsetRepo.findByActiveTrueOrderByName().stream()
            .map(e -> DictionaryItemDto.builder()
                .id(e.getSkillsetId()).code(e.getCode()).name(e.getName())
                .description(e.getDescription()).active(e.isActive())
                .createdAt(e.getCreatedAt()).updatedAt(e.getUpdatedAt()).build())
            .collect(Collectors.toList());
    }

    @Transactional
    public DictionaryItemDto createSkillset(DictionaryRequest req) {
        if (skillsetRepo.existsByCode(req.getCode()))
            throw new AppException("Code already exists: " + req.getCode(), HttpStatus.CONFLICT);
        var e = Skillset.builder()
            .code(req.getCode()).name(req.getName()).description(req.getDescription()).build();
        e.prePersist();
        var saved = skillsetRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getSkillsetId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).active(saved.isActive())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public DictionaryItemDto updateSkillset(Integer id, DictionaryRequest req) {
        var e = skillsetRepo.findById(id)
            .orElseThrow(() -> new AppException("Skillset not found", HttpStatus.NOT_FOUND));
        e.setName(req.getName()); e.setDescription(req.getDescription());
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = skillsetRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getSkillsetId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).active(saved.isActive())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public void toggleSkillset(Integer id) {
        var e = skillsetRepo.findById(id)
            .orElseThrow(() -> new AppException("Skillset not found", HttpStatus.NOT_FOUND));
        e.setActive(!e.isActive()); e.setUpdatedAt(OffsetDateTime.now());
        skillsetRepo.save(e);
    }

    // ── JobLevel ─────────────────────────────────────────

    public List<DictionaryItemDto> getJobLevels() {
        return jobLevelRepo.findAllByOrderBySortOrderAsc().stream()
            .filter(JobLevel::isActive)
            .map(e -> DictionaryItemDto.builder()
                .id(e.getJobLevelId()).code(e.getCode()).name(e.getName())
                .description(e.getDescription()).sortOrder(e.getSortOrder()).active(e.isActive())
                .createdAt(e.getCreatedAt()).updatedAt(e.getUpdatedAt()).build())
            .collect(Collectors.toList());
    }

    @Transactional
    public DictionaryItemDto createJobLevel(DictionaryRequest req) {
        if (jobLevelRepo.existsByCode(req.getCode()))
            throw new AppException("Code already exists: " + req.getCode(), HttpStatus.CONFLICT);
        var e = JobLevel.builder()
            .code(req.getCode()).name(req.getName()).description(req.getDescription())
            .sortOrder(req.getSortOrder() != null ? req.getSortOrder() : 0).build();
        e.prePersist();
        var saved = jobLevelRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getJobLevelId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).sortOrder(saved.getSortOrder())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public DictionaryItemDto updateJobLevel(Integer id, DictionaryRequest req) {
        var e = jobLevelRepo.findById(id)
            .orElseThrow(() -> new AppException("JobLevel not found", HttpStatus.NOT_FOUND));
        e.setName(req.getName()); e.setDescription(req.getDescription());
        if (req.getSortOrder() != null) e.setSortOrder(req.getSortOrder());
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = jobLevelRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getJobLevelId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).sortOrder(saved.getSortOrder())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public void deleteJobLevel(Integer id) {
        var e = jobLevelRepo.findById(id)
            .orElseThrow(() -> new AppException("JobLevel not found", HttpStatus.NOT_FOUND));
        e.setActive(false);
        e.setUpdatedAt(OffsetDateTime.now());
        jobLevelRepo.save(e);
    }

    // ── ProjectType ───────────────────────────────────────

    public List<DictionaryItemDto> getProjectTypes() {
        return projectTypeRepo.findByActiveTrueOrderByName().stream()
            .map(e -> DictionaryItemDto.builder()
                .id(e.getProjectTypeId()).code(e.getCode()).name(e.getName())
                .description(e.getDescription()).active(e.isActive())
                .createdAt(e.getCreatedAt()).updatedAt(e.getUpdatedAt()).build())
            .collect(Collectors.toList());
    }

    @Transactional
    public DictionaryItemDto createProjectType(DictionaryRequest req) {
        if (projectTypeRepo.existsByCode(req.getCode()))
            throw new AppException("Code already exists: " + req.getCode(), HttpStatus.CONFLICT);
        var e = ProjectType.builder()
            .code(req.getCode()).name(req.getName()).description(req.getDescription()).build();
        e.prePersist();
        var saved = projectTypeRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getProjectTypeId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).active(saved.isActive())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public DictionaryItemDto updateProjectType(Integer id, DictionaryRequest req) {
        var e = projectTypeRepo.findById(id)
            .orElseThrow(() -> new AppException("ProjectType not found", HttpStatus.NOT_FOUND));
        e.setName(req.getName()); e.setDescription(req.getDescription());
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = projectTypeRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getProjectTypeId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).active(saved.isActive())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public void toggleProjectType(Integer id) {
        var e = projectTypeRepo.findById(id)
            .orElseThrow(() -> new AppException("ProjectType not found", HttpStatus.NOT_FOUND));
        e.setActive(!e.isActive()); e.setUpdatedAt(OffsetDateTime.now());
        projectTypeRepo.save(e);
    }

    // ── ReportType ────────────────────────────────────────

    public List<DictionaryItemDto> getReportTypes() {
        return reportTypeRepo.findByActiveTrueOrderByName().stream()
            .map(e -> DictionaryItemDto.builder()
                .id(e.getReportTypeId()).code(e.getCode()).name(e.getName())
                .description(e.getDescription()).active(e.isActive())
                .createdAt(e.getCreatedAt()).updatedAt(e.getUpdatedAt()).build())
            .collect(Collectors.toList());
    }

    @Transactional
    public DictionaryItemDto createReportType(DictionaryRequest req) {
        if (reportTypeRepo.existsByCode(req.getCode()))
            throw new AppException("Code already exists: " + req.getCode(), HttpStatus.CONFLICT);
        var e = ReportType.builder()
            .code(req.getCode()).name(req.getName()).description(req.getDescription()).build();
        e.prePersist();
        var saved = reportTypeRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getReportTypeId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).active(saved.isActive())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public DictionaryItemDto updateReportType(Integer id, DictionaryRequest req) {
        var e = reportTypeRepo.findById(id)
            .orElseThrow(() -> new AppException("ReportType not found", HttpStatus.NOT_FOUND));
        e.setName(req.getName()); e.setDescription(req.getDescription());
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = reportTypeRepo.save(e);
        return DictionaryItemDto.builder().id(saved.getReportTypeId()).code(saved.getCode())
            .name(saved.getName()).description(saved.getDescription()).active(saved.isActive())
            .createdAt(saved.getCreatedAt()).updatedAt(saved.getUpdatedAt()).build();
    }

    @Transactional
    public void toggleReportType(Integer id) {
        var e = reportTypeRepo.findById(id)
            .orElseThrow(() -> new AppException("ReportType not found", HttpStatus.NOT_FOUND));
        e.setActive(!e.isActive()); e.setUpdatedAt(OffsetDateTime.now());
        reportTypeRepo.save(e);
    }
}
