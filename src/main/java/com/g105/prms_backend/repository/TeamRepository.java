package com.g105.prms_backend.repository;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Team;

public interface TeamRepository extends JpaRepository<Team, Integer> {
    List<Team> findByDeletedFalseOrderByTeamName();
}
