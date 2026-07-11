package com.g105.prms_backend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.g105.prms_backend.model.entity.StaffMember;

public interface StaffMemberRepository extends JpaRepository<StaffMember, UUID> {

    @Query("SELECT s FROM StaffMember s LEFT JOIN FETCH s.team WHERE s.deleted = false")
    List<StaffMember> findAllActiveWithTeam();
}