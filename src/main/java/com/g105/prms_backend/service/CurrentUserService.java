package com.g105.prms_backend.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CurrentUserService {

    private final UserAccountRepository userRepo;

    public UserAccount getAccount() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            throw new AppException("Chưa đăng nhập", HttpStatus.UNAUTHORIZED);
        }
        return userRepo.findByUsernameAndDeletedFalse(auth.getName())
                .orElseThrow(() -> new AppException("Không tìm thấy tài khoản người dùng", HttpStatus.UNAUTHORIZED));
    }

    /** SCR-27/28 — kiểm tra role của user hiện tại (truyền tên role, không prefix ROLE_). */
    public boolean hasRole(String role) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> ("ROLE_" + role).equals(a.getAuthority()));
    }

    public StaffMember getStaff() {
        StaffMember staff = getAccount().getStaff();
        if (staff == null) {
            throw new AppException("Tài khoản hiện tại không gắn với hồ sơ nhân viên nào",
                    HttpStatus.FORBIDDEN);
        }
        return staff;
    }
}
