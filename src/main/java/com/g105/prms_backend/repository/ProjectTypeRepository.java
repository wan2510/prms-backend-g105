package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ProjectType;

import java.util.List;
public interface ProjectTypeRepository extends JpaRepository<ProjectType, Integer> {
    List<ProjectType> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
    long countByActiveTrue();
}
