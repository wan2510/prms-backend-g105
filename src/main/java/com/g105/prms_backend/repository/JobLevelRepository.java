package com.g105.prms_backend.repository;
import com.g105.prms_backend.entity.JobLevel;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;
public interface JobLevelRepository extends JpaRepository<JobLevel, UUID> {
    List<JobLevel> findAllByOrderBySortOrderAsc();
    boolean existsByCode(String code);
}
