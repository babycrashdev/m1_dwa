package com.example.m1dwa.service;

import com.example.m1dwa.dto.PixelDTO;
import com.example.m1dwa.model.Pixel;
import com.example.m1dwa.model.Slot;
import com.example.m1dwa.model.Structure;
import com.example.m1dwa.model.User;
import com.example.m1dwa.repository.PixelRepository;
import com.example.m1dwa.repository.SlotRepository;
import com.example.m1dwa.repository.StructureRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Component
@RequiredArgsConstructor
@Slf4j
public class StructureScheduler {

    private final StructureRepository structureRepository;
    private final PixelRepository pixelRepository;
    private final SlotRepository slotRepository;
    private final GameConfigService gameConfigService;
    private final SimpMessagingTemplate messagingTemplate;

    @Scheduled(fixedRate = 60_000)
    @Transactional
    public void processStructuresTick() {
        List<Structure> structures = structureRepository.findAll();
        if (structures.isEmpty()) {
            return;
        }

        int gridSize = gameConfigService.getRplaceConfig().getGridSize();
        List<Object[]> ownershipRows = pixelRepository.findAllGridOwnership();
        Map<String, Long> ownerByCoord = new HashMap<>(ownershipRows.size());
        Set<String> capitalCoords = new HashSet<>();
        Map<Long, List<int[]>> ownedCoordsByUserId = new HashMap<>();

        for (Object[] row : ownershipRows) {
            int px = ((Number) row[0]).intValue();
            int py = ((Number) row[1]).intValue();
            Long rowOwnerId = row[2] != null ? ((Number) row[2]).longValue() : null;
            boolean rowCapital = row.length > 3 && Boolean.TRUE.equals(row[3]);

            String key = px + "," + py;
            if (rowOwnerId != null) {
                ownerByCoord.put(key, rowOwnerId);
                ownedCoordsByUserId.computeIfAbsent(rowOwnerId, k -> new ArrayList<>()).add(new int[]{px, py});
            }
            if (rowCapital) {
                capitalCoords.add(key);
            }
        }

        LocalDateTime now = LocalDateTime.now();

        for (Structure s : structures) {
            if (s.getOwner() == null || s.getOwner().getId() == null) {
                continue;
            }
            Long ownerId = s.getOwner().getId();
            int enemyCount = countAdjacentEnemies(s, ownerId, gridSize, ownerByCoord);
            boolean alive = true;

            if (enemyCount >= s.getSize()) {
                int newHp = s.getHp() - 1;
                s.setHp(newHp);
                s.setRegenToggle(false);
                s.setLastTickAt(now);

                if (newHp <= 0) {
                    alive = false;
                    Long structureId = s.getId();
                    Slot slot = s.getSlot();
                    Long slotId = slot != null ? slot.getId() : null;

                    if (slot != null) {
                        slot.setBroken(true);
                        slotRepository.save(slot);
                    }
                    structureRepository.delete(s);

                    Map<String, Object> payload = new HashMap<>();
                    payload.put("action", "DESTROYED");
                    payload.put("structureId", structureId);
                    payload.put("slotId", slotId);
                    sendAfterCommit("/topic/structures", payload);
                    log.info("Structure {} ({}) détruite par siège !", structureId, s.getBuildingType());
                } else {
                    structureRepository.save(s);
                    sendAfterCommit("/topic/structures", Map.of(
                            "action", "UPDATED",
                            "structure", StructureService.toDTO(s)
                    ));
                }
            } else if (s.getHp() < s.getMaxHp()) {
                boolean nextToggle = !s.isRegenToggle();
                s.setRegenToggle(nextToggle);
                s.setLastTickAt(now);

                // Régénère +1 PV un cycle sur deux (= toutes les 2 minutes)
                if (!nextToggle) {
                    s.setHp(Math.min(s.getMaxHp(), s.getHp() + 1));
                    structureRepository.save(s);
                    sendAfterCommit("/topic/structures", Map.of(
                            "action", "UPDATED",
                            "structure", StructureService.toDTO(s)
                    ));
                } else {
                    structureRepository.save(s);
                }
            }

            if (alive && s.getHp() > 0) {
                double expansionChance = switch (s.getBuildingType().toUpperCase()) {
                    case "FACTORY" -> 0.02;
                    case "EXPEDITION" -> 0.05;
                    default -> 0.0;
                };

                if (expansionChance > 0.0 && nextRandomDouble() < expansionChance) {
                    expandTerritoryByOnePixel(s.getOwner(), gridSize, ownerByCoord, capitalCoords, ownedCoordsByUserId, now);
                }
            }
        }
    }

    private int countAdjacentEnemies(Structure s, Long ownerId, int gridSize, Map<String, Long> ownerByCoord) {
        int count = 0;
        int sx = s.getX();
        int sy = s.getY();
        int size = s.getSize();

        // Bord haut et bas (hors coins diagonaux)
        for (int px = sx; px < sx + size; px++) {
            if (sy - 1 >= 0 && isEnemy(ownerByCoord.get(px + "," + (sy - 1)), ownerId)) {
                count++;
            }
            if (sy + size < gridSize && isEnemy(ownerByCoord.get(px + "," + (sy + size)), ownerId)) {
                count++;
            }
        }

        // Bord gauche et droite (hors coins diagonaux)
        for (int py = sy; py < sy + size; py++) {
            if (sx - 1 >= 0 && isEnemy(ownerByCoord.get((sx - 1) + "," + py), ownerId)) {
                count++;
            }
            if (sx + size < gridSize && isEnemy(ownerByCoord.get((sx + size) + "," + py), ownerId)) {
                count++;
            }
        }

        return count;
    }

    private boolean isEnemy(Long cellOwnerId, Long ownerId) {
        return cellOwnerId != null && !cellOwnerId.equals(ownerId);
    }

    private void expandTerritoryByOnePixel(
            User owner,
            int gridSize,
            Map<String, Long> ownerByCoord,
            Set<String> capitalCoords,
            Map<Long, List<int[]>> ownedCoordsByUserId,
            LocalDateTime now) {
        List<int[]> owned = ownedCoordsByUserId.get(owner.getId());
        if (owned == null || owned.isEmpty()) {
            return;
        }

        Set<String> seenKeys = new HashSet<>();
        List<int[]> candidateList = new ArrayList<>();
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] coord : owned) {
            for (int[] d : dirs) {
                int nx = coord[0] + d[0];
                int ny = coord[1] + d[1];
                if (nx >= 0 && nx < gridSize && ny >= 0 && ny < gridSize) {
                    String key = nx + "," + ny;
                    if (!ownerByCoord.containsKey(key) && !capitalCoords.contains(key) && seenKeys.add(key)) {
                        candidateList.add(new int[]{nx, ny});
                    }
                }
            }
        }

        if (candidateList.isEmpty()) {
            return;
        }

        int[] target = candidateList.get(nextRandomInt(candidateList.size()));
        int tx = target[0];
        int ty = target[1];

        List<Pixel> locked = pixelRepository.findAllInAreaWithLock(tx, tx, ty, ty);
        if (locked.isEmpty()) {
            return;
        }
        Pixel chosen = locked.get(0);
        if (chosen.getLastModifiedBy() != null || chosen.isCapital()) {
            return;
        }

        chosen.setLastModifiedBy(owner);
        chosen.setLastModifiedAt(now);
        if (chosen.getColor() == null || "#FFFFFF".equalsIgnoreCase(chosen.getColor())) {
            chosen.setColor("#3690EA");
        }
        pixelRepository.save(chosen);

        String chosenKey = tx + "," + ty;
        ownerByCoord.put(chosenKey, owner.getId());
        owned.add(new int[]{tx, ty});

        PixelDTO dto = new PixelDTO(
                chosen.getX(),
                chosen.getY(),
                chosen.getColor(),
                chosen.getPrice(),
                owner.getUsername(),
                chosen.getLastModifiedAt(),
                chosen.getBiome(),
                chosen.isCapital(),
                true
        );
        sendAfterCommit("/topic/board", dto);
    }

    private void sendAfterCommit(String destination, Object payload) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    messagingTemplate.convertAndSend(destination, payload);
                }
            });
        } else {
            messagingTemplate.convertAndSend(destination, payload);
        }
    }

    protected double nextRandomDouble() {
        return ThreadLocalRandom.current().nextDouble();
    }

    protected int nextRandomInt(int bound) {
        return ThreadLocalRandom.current().nextInt(bound);
    }
}
