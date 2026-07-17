package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** SCR-06/SCR-07 staff row/detail shape. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffMemberDto {

    private Integer id;
    private String employeeCode;
    private String fullName;
    private String email;
    private String username;
    private String phone;

    private String team;
    private Integer teamId;
    private String department;

    private Integer jobPositionId;
    private String jobPositionName;
    private Integer jobLevelId;
    private String jobLevelName;

    private List<Integer> skillIds;
    private List<String> skillNames;

    private String contractType;
    private LocalDate startDate;
    private LocalDate endDate;

    private String systemRole;
    private String status;

    /**
     * Populated ONCE in the create response so HR can hand the credentials to
     * the new staff member (the hash is otherwise unrecoverable). Never
     * persisted, never returned by any other endpoint.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String temporaryPassword;
}
