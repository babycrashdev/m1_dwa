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
        List<Pixel> allPixels = pixelRepository.findAll();
        Map<String, Pixel> pixelMap = new HashMap<>(allPixels.size());
        Map<Long, List<Pixel>> ownedPixelsByUserId = new HashMap<>();

        for (Pixel p : allPixels) {
            pixelMap.put(p.getX() + "," + p.getY(), p);
            if (p.getLastModifiedBy() != null && p.getLastModifiedBy().getId() != null) {
                ownedPixelsByUserId
                        .computeIfAbsent(p.getLastModifiedBy().getId(), k -> new ArrayList<>())
                        .add(p);
            }
        }

        LocalDateTime now = LocalDateTime.now();

        for (Structure s : structures) {
            if (s.getOwner() == null || s.getOwner().getId() == null) {
                continue;
            }
            Long ownerId = s.getOwner().getId();
            int enemyCount = countAdjacentEnemies(s, ownerId, gridSize, pixelMap);
            boolean alive = true;

            if (enemyCount >= s.getSize()) {
                int newHp = s.getHp() - 1;
                s.setHp(newHp);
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
                    messagingTemplate.convertAndSend("/topic/structures", payload);
                    log.info("Structure {} ({}) détruite par siège !", structureId, s.getBuildingType());
                } else {
                    structureRepository.save(s);
                    messagingTemplate.convertAndSend("/topic/structures", Map.of(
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
                    messagingTemplate.convertAndSend("/topic/structures", Map.of(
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
                    expandTerritoryByOnePixel(s.getOwner(), gridSize, pixelMap, ownedPixelsByUserId, now);
                }
            }
        }
    }

    private int countAdjacentEnemies(Structure s, Long ownerId, int gridSize, Map<String, Pixel> pixelMap) {
        int count = 0;
        int sx = s.getX();
        int sy = s.getY();
        int size = s.getSize();

        // Bord haut et bas (hors coins diagonaux)
        for (int px = sx; px < sx + size; px++) {
            if (sy - 1 >= 0 && isEnemy(pixelMap.get(px + "," + (sy - 1)), ownerId)) {
                count++;
            }
            if (sy + size < gridSize && isEnemy(pixelMap.get(px + "," + (sy + size)), ownerId)) {
                count++;
            }
        }

        // Bord gauche et droite (hors coins diagonaux)
        for (int py = sy; py < sy + size; py++) {
            if (sx - 1 >= 0 && isEnemy(pixelMap.get((sx - 1) + "," + py), ownerId)) {
                count++;
            }
            if (sx + size < gridSize && isEnemy(pixelMap.get((sx + size) + "," + py), ownerId)) {
                count++;
            }
        }

        return count;
    }

    private boolean isEnemy(Pixel p, Long ownerId) {
        return p != null && p.getLastModifiedBy() != null && !p.getLastModifiedBy().getId().equals(ownerId);
    }

    private void expandTerritoryByOnePixel(
            User owner,
            int gridSize,
            Map<String, Pixel> pixelMap,
            Map<Long, List<Pixel>> ownedPixelsByUserId,
            LocalDateTime now) {
        List<Pixel> owned = ownedPixelsByUserId.get(owner.getId());
        if (owned == null || owned.isEmpty()) {
            return;
        }

        Set<Pixel> candidates = new HashSet<>();
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (Pixel p : owned) {
            for (int[] d : dirs) {
                int nx = p.getX() + d[0];
                int ny = p.getY() + d[1];
                if (nx >= 0 && nx < gridSize && ny >= 0 && ny < gridSize) {
                    Pixel neighbor = pixelMap.get(nx + "," + ny);
                    if (neighbor != null && neighbor.getLastModifiedBy() == null && !neighbor.isCapital()) {
                        candidates.add(neighbor);
                    }
                }
            }
        }

        if (candidates.isEmpty()) {
            return;
        }

        List<Pixel> candidateList = new ArrayList<>(candidates);
        Pixel chosen = candidateList.get(nextRandomInt(candidateList.size()));
        chosen.setLastModifiedBy(owner);
        chosen.setLastModifiedAt(now);
        if (chosen.getColor() == null || "#FFFFFF".equalsIgnoreCase(chosen.getColor())) {
            chosen.setColor("#3690EA");
        }
        pixelRepository.save(chosen);
        owned.add(chosen);

        PixelDTO dto = new PixelDTO(
                chosen.getX(),
                chosen.getY(),
                chosen.getColor(),
                chosen.getPrice(),
                owner.getUsername(),
                chosen.getLastModifiedAt(),
                chosen.getBiome(),
                chosen.isCapital()
        );
        messagingTemplate.convertAndSend("/topic/board", dto);
    }

    protected double nextRandomDouble() {
        return ThreadLocalRandom.current().nextDouble();
    }

    protected int nextRandomInt(int bound) {
        return ThreadLocalRandom.current().nextInt(bound);
    }
}
