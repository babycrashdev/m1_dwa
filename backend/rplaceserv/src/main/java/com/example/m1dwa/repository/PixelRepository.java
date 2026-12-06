package com.example.m1dwa.repository;

import com.example.m1dwa.dto.PixelDTO;
import com.example.m1dwa.model.Pixel;
import com.example.m1dwa.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PixelRepository extends JpaRepository<Pixel, Long> {
    Optional<Pixel> findByXAndY(int x, int y);

    List<Pixel> findByLastModifiedBy(User user);

    /*Requête SQL optimisée et refaite avec l'aide de l'IA (Désolé madame Lacayrelle) */
    @Query("SELECT new com.example.m1dwa.dto.PixelDTO(p.x, p.y, p.color, p.price, u.username, p.lastModifiedAt, p.biome, p.isCapital) " +
           "FROM Pixel p LEFT JOIN p.lastModifiedBy u " +
           "WHERE p.x < :size AND p.y < :size")
    List<PixelDTO> findAllSimplified(int size);

    /*Requête SQL optimisée et refaite avec l'aide de l'IA */
    @Query("SELECT p FROM Pixel p WHERE p.x >= :minX AND p.x <= :maxX AND p.y >= :minY AND p.y <= :maxY")
    List<Pixel> findAllInArea(@Param("minX") int minX, @Param("maxX") int maxX, @Param("minY") int minY, @Param("maxY") int maxY);
    
    /*Requête SQL optimisée et refaite avec l'aide de l'IA */
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pixel p WHERE p.x >= :minX AND p.x <= :maxX AND p.y >= :minY AND p.y <= :maxY")
    List<Pixel> findAllInAreaWithLock(@Param("minX") int minX, @Param("maxX") int maxX, @Param("minY") int minY, @Param("maxY") int maxY);

    @Query("SELECT p FROM Pixel p WHERE p.lastModifiedBy = :user AND p.x >= :minX AND p.x <= :maxX AND p.y >= :minY AND p.y <= :maxY")
    List<Pixel> findOwnedInArea(
            @Param("user") User user,
            @Param("minX") int minX,
            @Param("maxX") int maxX,
            @Param("minY") int minY,
            @Param("maxY") int maxY);

    @Query("SELECT p.x, p.y, u.id, p.isCapital FROM Pixel p LEFT JOIN p.lastModifiedBy u")
    List<Object[]> findAllGridOwnership();

    boolean existsByXAndY(int x, int y);
    boolean existsByLastModifiedBy(User user);
    boolean existsByLastModifiedByAndIsCapitalTrue(User user);
    List<Pixel> findByIsCapitalTrue();
    long countByLastModifiedBy(User user);
    
    /*Requête SQL optimisée et refaite avec l'aide de l'IA */
    @Query("SELECT MIN(p.lastModifiedAt) FROM Pixel p WHERE p.lastModifiedBy = :user")
    Optional<LocalDateTime> findOldestPixelDateByUser(@Param("user") User user);

    @Query("SELECT p.lastModifiedBy.id, COUNT(p), MIN(p.lastModifiedAt) " +
           "FROM Pixel p WHERE p.lastModifiedBy IS NOT NULL GROUP BY p.lastModifiedBy.id")
    List<Object[]> findPixelStatsByUser();
}
