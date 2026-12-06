/* Aider par l'IA pour structurer et faire fonctionner correctement */
package com.example.m1dwa.controller;

import com.example.m1dwa.dto.SlotDTO;
import com.example.m1dwa.model.Slot;
import com.example.m1dwa.repository.StructureRepository;
import com.example.m1dwa.service.SlotService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/user/clicker/map")
@RequiredArgsConstructor
public class MapController {

    private final SlotService slotService;
    private final StructureRepository structureRepository;

    @GetMapping
    public ResponseEntity<List<SlotDTO>> getMap(Authentication authentication) {
        return ResponseEntity.ok(convertToDTO(slotService.getSlots(authentication.getName())));
    }

    @PostMapping("/unlock")
    public ResponseEntity<List<SlotDTO>> unlockSlot(@RequestBody Map<String, Integer> request, Authentication authentication) {
        int slotIndex = requireSlotIndex(request);
        return ResponseEntity.ok(convertToDTO(slotService.unlockSlot(authentication.getName(), slotIndex)));
    }

    @PostMapping("/place")
    public ResponseEntity<List<SlotDTO>> placeBuilding(
            @RequestBody Map<String, Object> request,
            Authentication authentication) {
        if (request == null || !(request.get("slotIndex") instanceof Number slotNum)) {
            throw new IllegalArgumentException("slotIndex requis");
        }
        Object rawType = request.get("buildingType");
        if (!(rawType instanceof String buildingType) || buildingType.isBlank()) {
            throw new IllegalArgumentException("buildingType requis");
        }
        return ResponseEntity.ok(convertToDTO(slotService.placeBuilding(authentication.getName(), slotNum.intValue(), buildingType)));
    }

    @PostMapping("/boost")
    public ResponseEntity<List<SlotDTO>> activateBoost(
            @RequestBody Map<String, Integer> request,
            Authentication authentication) {
        int slotIndex = requireSlotIndex(request);
        return ResponseEntity.ok(convertToDTO(slotService.activateBoost(authentication.getName(), slotIndex)));
    }

    @PostMapping("/boost-all")
    public ResponseEntity<List<SlotDTO>> activateAllBoosts(Authentication authentication) {
        return ResponseEntity.ok(convertToDTO(slotService.activateAllBoosts(authentication.getName())));
    }

    @PostMapping("/destroy")
    public ResponseEntity<List<SlotDTO>> destroyBuilding(
            @RequestBody Map<String, Integer> request,
            Authentication authentication) {
        int slotIndex = requireSlotIndex(request);
        return ResponseEntity.ok(convertToDTO(slotService.destroyBuilding(authentication.getName(), slotIndex)));
    }

    @PostMapping("/repair")
    public ResponseEntity<List<SlotDTO>> repairSlot(
            @RequestBody Map<String, Integer> request,
            Authentication authentication) {
        int slotIndex = requireSlotIndex(request);
        return ResponseEntity.ok(convertToDTO(slotService.repairSlot(authentication.getName(), slotIndex)));
    }

    @PostMapping("/parcel-spawned")
    public ResponseEntity<List<SlotDTO>> parcelSpawned(
            @RequestBody Map<String, Integer> request,
            Authentication authentication) {
        int slotIndex = requireSlotIndex(request);
        return ResponseEntity.ok(convertToDTO(slotService.setParcelState(authentication.getName(), slotIndex, true)));
    }

    @PostMapping("/parcel-collected")
    public ResponseEntity<List<SlotDTO>> parcelCollected(
            @RequestBody Map<String, Integer> request,
            Authentication authentication) {
        int slotIndex = requireSlotIndex(request);
        return ResponseEntity.ok(convertToDTO(slotService.setParcelState(authentication.getName(), slotIndex, false)));
    }

    private int requireSlotIndex(Map<String, Integer> request) {
        if (request == null || request.get("slotIndex") == null) {
            throw new IllegalArgumentException("slotIndex requis");
        }
        return request.get("slotIndex");
    }

    private List<SlotDTO> convertToDTO(List<Slot> slots) {
        Set<Long> deployedSlotIds = slots.isEmpty()
                ? Collections.emptySet()
                : structureRepository.findBySlotIn(slots).stream()
                        .filter(st -> st.getSlot() != null && st.getSlot().getId() != null)
                        .map(st -> st.getSlot().getId())
                        .collect(Collectors.toSet());

        return slots.stream().map(s -> {
            SlotDTO dto = new SlotDTO();
            dto.setId(s.getId());
            dto.setSlotIndex(s.getSlotIndex());
            dto.setUnlocked(s.isUnlocked());
            dto.setBuildingType(s.getBuildingType());
            if (s.getLastBoostAt() != null) {
                dto.setLastBoostAt(s.getLastBoostAt().toInstant(ZoneOffset.UTC).toEpochMilli());
            }
            if (s.getLastAutoBonusAt() != null) {
                dto.setLastAutoBonusAt(s.getLastAutoBonusAt().toInstant(ZoneOffset.UTC).toEpochMilli());
            }
            dto.setParcelPresent(s.isParcelPresent());
            dto.setBroken(s.isBroken());
            dto.setDeployedOnRplace(s.getId() != null && deployedSlotIds.contains(s.getId()));
            return dto;
        }).collect(Collectors.toList());
    }
}
