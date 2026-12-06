package com.example.m1dwa.repository;

import com.example.m1dwa.model.Slot;
import com.example.m1dwa.model.Structure;
import com.example.m1dwa.model.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StructureRepository extends JpaRepository<Structure, Long> {

    @Override
    @EntityGraph(attributePaths = {"owner", "slot"})
    List<Structure> findAll();

    boolean existsBySlot(Slot slot);

    Optional<Structure> findBySlot(Slot slot);

    List<Structure> findBySlotIn(List<Slot> slots);

    List<Structure> findByOwner(User owner);

    long countByOwnerAndBuildingType(User owner, String buildingType);

    @Query("SELECT s FROM Structure s WHERE s.x < :endX AND (s.x + s.size) > :startX AND s.y < :endY AND (s.y + s.size) > :startY")
    List<Structure> findOverlapping(
            @Param("startX") int startX,
            @Param("endX") int endX,
            @Param("startY") int startY,
            @Param("endY") int endY);
}
