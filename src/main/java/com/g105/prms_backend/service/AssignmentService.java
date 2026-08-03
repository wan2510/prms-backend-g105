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

    @Transactional
    public void updateAssignment(Long assignmentId, UpdateAssignmentRequest req) {
        Allocation assignment = assignmentRepo.findById(assignmentId)
            .orElseThrow(() -> new AppException("Không tìm thấy phân công", HttpStatus.NOT_FOUND));

        if (req.getStartDate() != null) {
            assignment.setStartDate(req.getStartDate());
        }
        if (req.getEndDate() != null) {
            assignment.setEndDate(req.getEndDate());
        }
        if (req.getAllocationPercent() != null) {
            assignment.setAllocationPercent(req.getAllocationPercent());
        }
        assignment.setUpdatedAt(OffsetDateTime.now());
        assignmentRepo.save(assignment);
    }

    @Transactional
    public void substituteAssignment(Long assignmentId, SubstituteAssignmentRequest req) {
        Allocation assignment = assignmentRepo.findById(assignmentId)
            .orElseThrow(() -> new AppException("Không tìm thấy phân công", HttpStatus.NOT_FOUND));

        Staff newStaff = staffRepo.findById(req.getNewStaffId())
            .orElseThrow(() -> new AppException("Không tìm thấy nhân sự thay thế phù hợp", HttpStatus.NOT_FOUND));

        assignment.setStaff(newStaff);
        assignment.setUpdatedAt(OffsetDateTime.now());
        assignmentRepo.save(assignment);
    }
}
