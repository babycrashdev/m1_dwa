package com.example.m1dwa.service;

import com.example.m1dwa.config.UpgradeDefinition;
import com.example.m1dwa.dto.StructureDTO;
import com.example.m1dwa.model.Pixel;
import com.example.m1dwa.model.Slot;
import com.example.m1dwa.model.Structure;
import com.example.m1dwa.model.User;
import com.example.m1dwa.repository.PixelRepository;
import com.example.m1dwa.repository.SlotRepository;
import com.example.m1dwa.repository.StructureRepository;
import com.example.m1dwa.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class StructureService {

    private final StructureRepository structureRepository;
    private final SlotRepository slotRepository;
    private final UserRepository userRepository;
    private final PixelRepository pixelRepository;
    private final GameConfigService gameConfigService;
    private final SimpMessagingTemplate messagingTemplate;

    @Transactional(readOnly = true)
    public List<StructureDTO> getAllStructures() {
        return structureRepository.findAll().stream()
                .map(StructureService::toDTO)
                .toList();
    }

    @Transactional
    public StructureDTO deployStructure(String username, int slotIndex, int x, int y) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur non trouvé"));

        Slot slot = slotRepository.findByUserAndSlotIndex(user, slotIndex)
                .orElseThrow(() -> new IllegalArgumentException("Slot non trouvé"));

        if (!slot.isUnlocked()) {
            throw new IllegalArgumentException("Le slot est verrouillé");
        }
        if (slot.getBuildingType() == null || slot.getBuildingType().isBlank()) {
            throw new IllegalArgumentException("Aucun bâtiment présent sur ce slot");
        }
        if (slot.isBroken()) {
            throw new IllegalArgumentException("Ce bâtiment est cassé et doit être réparé avant déploiement");
        }
        if (structureRepository.existsBySlot(slot)) {
            throw new IllegalArgumentException("Ce slot est déjà déployé sur la carte");
        }

        String buildingType = slot.getBuildingType().toUpperCase();
        UpgradeDefinition def = gameConfigService.getUpgrades().get(buildingType);
        if (def == null || !"BUILDING".equals(def.getCategory()) || def.getSize() <= 0 || def.getMaxHp() <= 0) {
            throw new IllegalArgumentException("Configuration bâtiment invalide pour le déploiement: " + buildingType);
        }

        int size = def.getSize();
        int gridSize = gameConfigService.getRplaceConfig().getGridSize();

        if (x < 0 || y < 0 || x + size > gridSize || y + size > gridSize) {
            throw new IllegalArgumentException("Zone hors des limites de la grille");
        }

        List<Pixel> areaPixels = pixelRepository.findAllInAreaWithLock(x, x + size - 1, y, y + size - 1);
        if (areaPixels.size() != size * size) {
            throw new IllegalArgumentException("Zone incomplète sur la grille");
        }

        for (Pixel pixel : areaPixels) {
            if (pixel.getLastModifiedBy() == null || !pixel.getLastModifiedBy().getId().equals(user.getId())) {
                throw new IllegalArgumentException("Toutes les cases " + size + "x" + size + " doivent vous appartenir");
            }
            if (pixel.isCapital()) {
                throw new IllegalArgumentException("Impossible de déployer un bâtiment sur une Capitale");
            }
        }

        List<Structure> overlapping = structureRepository.findOverlapping(x, x + size, y, y + size);
        if (!overlapping.isEmpty()) {
            throw new IllegalArgumentException("Zone déjà occupée par un autre bâtiment");
        }

        Structure structure = new Structure();
        structure.setOwner(user);
        structure.setSlot(slot);
        structure.setBuildingType(buildingType);
        structure.setX(x);
        structure.setY(y);
        structure.setSize(size);
        structure.setHp(def.getMaxHp());
        structure.setMaxHp(def.getMaxHp());
        structure.setLastTickAt(LocalDateTime.now());
        structure.setRegenToggle(false);

        Structure saved = structureRepository.save(structure);
        StructureDTO dto = toDTO(saved);

        messagingTemplate.convertAndSend("/topic/structures", Map.of(
                "action", "CREATED",
                "structure", dto
        ));

        log.info("Structure {} ({}x{}) déployée en ({}, {}) par {} (slot {})",
                buildingType, size, size, x, y, username, slotIndex);
        return dto;
    }

    public static StructureDTO toDTO(Structure s) {
        return new StructureDTO(
                s.getId(),
                s.getOwner() != null ? s.getOwner().getUsername() : null,
                s.getBuildingType(),
                s.getX(),
                s.getY(),
                s.getSize(),
                s.getHp(),
                s.getMaxHp(),
                s.getSlot() != null ? s.getSlot().getId() : null
        );
    }
}
