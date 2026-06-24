package com.g105.prms_backend.repository;
import com.g105.prms_backend.entity.StaffMember;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface StaffMemberRepository extends JpaRepository<StaffMember, UUID> {}
