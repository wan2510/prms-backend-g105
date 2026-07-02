package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.StaffMember;

import java.util.UUID;
public interface StaffMemberRepository extends JpaRepository<StaffMember, UUID> {}
