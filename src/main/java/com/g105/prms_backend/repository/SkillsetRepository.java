package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Skillset;

import java.util.List;
import java.util.UUID;
public interface SkillsetRepository extends JpaRepository<Skillset, UUID> {
    List<Skillset> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
}
