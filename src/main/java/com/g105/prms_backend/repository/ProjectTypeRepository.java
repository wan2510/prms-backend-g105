package com.g105.prms_backend.repository;
import com.g105.prms_backend.entity.ProjectType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;
public interface ProjectTypeRepository extends JpaRepository<ProjectType, UUID> {
    List<ProjectType> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
    long countByActiveTrue();
}
