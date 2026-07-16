package com.g105.prms_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.g105.prms_backend.model.entity.Project;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {
}
