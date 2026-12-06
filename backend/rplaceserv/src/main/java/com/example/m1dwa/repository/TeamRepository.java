package com.example.m1dwa.repository;

import com.example.m1dwa.dto.TeamSummaryDTO;
import com.example.m1dwa.model.Team;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TeamRepository extends JpaRepository<Team, Long> {
    boolean existsByNameIgnoreCase(String name);
    Optional<Team> findByNameIgnoreCase(String name);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Team t WHERE t.id = :id")
    Optional<Team> findByIdWithLock(@Param("id") Long id);

    @Query("SELECT new com.example.m1dwa.dto.TeamSummaryDTO(t.id, t.name, l.username, COUNT(m.id), :maxMembers) " +
            "FROM Team t JOIN t.leader l LEFT JOIN t.members m " +
            "GROUP BY t.id, t.name, l.username " +
            "ORDER BY t.id ASC")
    List<TeamSummaryDTO> findAllTeamSummaries(@Param("maxMembers") int maxMembers);
}
