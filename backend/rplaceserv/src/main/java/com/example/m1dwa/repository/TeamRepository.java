package com.example.m1dwa.repository;

import com.example.m1dwa.model.Team;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TeamRepository extends JpaRepository<Team, Long> {
    boolean existsByNameIgnoreCase(String name);
    Optional<Team> findByNameIgnoreCase(String name);
}
