package com.g105.prms_backend.repository;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ResolveWay;

public interface ResolveWayRepository extends JpaRepository<ResolveWay, Integer> {
    Optional<ResolveWay> findByCode(String code);
}
