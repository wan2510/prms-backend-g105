package com.g105.prms_backend.model.entity;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "staff")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StaffMember {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "staff_id")
    private Integer staffId;

    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;

    // UC-01 BR-01 / UC-14 BR-01: Employee Code — required on the HR form, unique
    // across all StaffMember records. Nullable at DB level because legacy rows
    // predate the column; uniqueness is enforced app-side
    // (StaffMemberRepository.findByEmployeeCodeIgnoreCaseAndDeletedFalse).
    @Column(name = "employee_code", length = 50, unique = true)
    private String employeeCode;

    // FDS SCR-07 personal info panel (Name, Email, Phone, Team).
    @Column(name = "phone", length = 20)
    private String phone;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Team team;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_position_id")
    private JobPosition jobPosition;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_level_id")
    private JobLevel jobLevel;

    // Bộ phận: text tự do (HR nhập tay, không phải dictionary có sẵn) - khớp đúng
    // field "department" (string) mà HREmployeesPage.jsx đang gửi/đọc.
    @Column(name = "department", length = 150)
    private String department;

    // Kỹ năng: nhiều-nhiều với skill_set, qua bảng phụ staff_member_skillset.
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "staff_member_skillset", joinColumns = @JoinColumn(name = "staff_id"), inverseJoinColumns = @JoinColumn(name = "skill_id"))
    @Builder.Default
    private Set<Skillset> skills = new HashSet<>();

    @Column(name = "contract_type", nullable = false, length = 30)
    private String contractType;

    @Column(name = "active_from")
    private LocalDate activeFrom;

    @Column(name = "active_to")
    private LocalDate activeTo;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (email == null) email = (employeeCode != null ? employeeCode : "staff" + System.nanoTime()) + "@prms.local";
    }
}