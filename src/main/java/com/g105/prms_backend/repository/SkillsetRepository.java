package com.g105.prms_backend.repository;
import com.g105.prms_backend.entity.Skillset;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;
public interface SkillsetRepository extends JpaRepository<Skillset, UUID> {
    List<Skillset> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
}
