package com.g105.prms_backend.service;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.staffself.MyAssignmentDto;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffSelfService {

    private final AssignmentRepository assignmentRepo;
    private final UserAccountRepository userRepo;

    private java.util.UUID currentStaffId() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        var account = userRepo.findByUsernameAndDeletedFalse(username)
                .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED));
        return account.getStaff().getStaffId();
    }

    public List<MyAssignmentDto> getMyAssignments() {
        var staffId = currentStaffId();
        return assignmentRepo.findAllByStaffOrderByStartDateDesc(staffId).stream()
                .map(a -> MyAssignmentDto.builder()
                .assignmentId(a.getAssignmentId())
                .projectName(a.getProject().getProjectName())
                .allocationPercent(a.getAllocationPercent())
                .startDate(a.getStartDate())
                .endDate(a.getEndDate())
                .status(a.getStatus())
                .build())
                .collect(Collectors.toList());
    }

    /**
     * Việc đang/sắp diễn ra (dùng cho phần "Lịch phân công" gộp chung, xem giải
     * thích ở FE).
     */
    public List<MyAssignmentDto> getMyUpcomingAssignments() {
        LocalDate today = LocalDate.now();
        return getMyAssignments().stream()
                .filter(a -> a.getEndDate() == null || !a.getEndDate().isBefore(today))
                .collect(Collectors.toList());
    }
}
