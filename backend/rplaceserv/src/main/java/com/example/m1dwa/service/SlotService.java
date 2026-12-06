package com.example.m1dwa.service;

import com.example.m1dwa.config.ClickerConfig;
import com.example.m1dwa.config.UpgradeDefinition;
import com.example.m1dwa.model.Slot;
import com.example.m1dwa.model.Structure;
import com.example.m1dwa.model.Upgrade;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.SlotRepository;
import com.example.m1dwa.repository.StructureRepository;
import com.example.m1dwa.repository.UpgradeRepository;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class SlotService {

    private final SlotRepository slotRepository;
    private final StructureRepository structureRepository;
    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final UpgradeRepository upgradeRepository;
    private final GameConfigService gameConfigService;
    private final ScoreboardService scoreboardService;
    private final UserStatsService userStatsService;
    private final SimpMessagingTemplate messagingTemplate;

    @Transactional
    public List<Slot> getSlots(String username) {
        User user = userRepository.findByUsername(username).orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));
        List<Slot> slots = slotRepository.findByUserOrderBySlotIndexAsc(user);
        
        if (slots.isEmpty()) {
            ensureSlotsInitialized(user);
            slots = slotRepository.findByUserOrderBySlotIndexAsc(user);
        }
        
        return slots;
    }

    @Transactional
    public void initializeSlotsForUser(User user) {
        ensureSlotsInitialized(user);
    }

    private void ensureSlotsInitialized(User user) {
        List<Slot> existing = slotRepository.findByUserOrderBySlotIndexAsc(user);
        if (!existing.isEmpty()) return;

        int maxSlots = gameConfigService.getClickerConfig().getMaxSlots();
        List<Slot> toSave = new ArrayList<>(maxSlots);
        for (int i = 0; i < maxSlots; i++) {
            Slot slot = new Slot();
            slot.setUser(user);
            slot.setSlotIndex(i);
            slot.setUnlocked(gameConfigService.getClickerConfig().isFirstSlotFree() && i == 0);
            toSave.add(slot);
        }
        slotRepository.saveAllAndFlush(toSave);
    }

    @Transactional
    /* Utilistaion de l'IA pour l'aide à la realisation et surtout le debbugage */
    public List<Slot> unlockSlot(String username, int slotIndex) {
        Wallet wallet = walletRepository.findByUserUsernameWithLock(username)
                .orElseThrow(() -> new RuntimeException("Portefeuille non trouvé"));
        
        User user = wallet.getUser();


        List<Slot> slots = getSlots(username);
        Slot target = slots.stream()
                .filter(s -> s.getSlotIndex() == slotIndex)
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Slot non trouvé"));

        if (target.isUnlocked()) {
            throw new RuntimeException("Ce slot est déjà débloqué");
        }

        long unlockedCount = slots.stream().filter(Slot::isUnlocked).count();
        ClickerConfig config = gameConfigService.getClickerConfig();
        
        long price = (long) (config.getSlotBasePrice() * Math.pow(config.getSlotPriceMultiplier(), unlockedCount));

        int updated = walletRepository.decrementMoneys(user.getId(), price);

        if (updated == 0) {
            throw new RuntimeException("Pas assez d'argent (Prix: " + price + ")");
        }


        target.setUnlocked(true);
        target.setLastAutoBonusAt(LocalDateTime.now());
        slotRepository.save(target);
        userStatsService.addMoneySpent(user, price);
        scoreboardService.pushScoreboard();

        log.info("{} a débloqué le slot {} pour {}", username, slotIndex, price);
        return slots;
    }

    @Transactional
    /* Utilistaion de l'IA pour l'aide à la realisation et surtout le debbugage */
    public List<Slot> placeBuilding(String username, int slotIndex, String buildingType) {
        if (buildingType == null || buildingType.isBlank()) {
            throw new IllegalArgumentException("Type de bâtiment requis");
        }
        String normalizedType = buildingType.trim().toUpperCase();
        UpgradeDefinition config = gameConfigService.getUpgrades().get(normalizedType);
        if (config == null || !"BUILDING".equals(config.getCategory())) {
            throw new IllegalArgumentException("Type de bâtiment invalide : " + buildingType);
        }

        User user = userRepository.findByUsername(username).orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

        Slot slot = slotRepository.findByUserAndSlotIndex(user, slotIndex).orElseThrow(() -> new RuntimeException("Slot non trouvé"));

        if (!slot.isUnlocked()) {
            throw new RuntimeException("Le slot est verrouillé");
        }
        if (slot.isBroken()) {
            throw new IllegalArgumentException("Ce slot est cassé et doit être réparé avant toute modification");
        }
        if (structureRepository.existsBySlot(slot)) {
            throw new IllegalArgumentException("Ce slot est actuellement déployé sur r/place");
        }

        Upgrade upgrade = upgradeRepository.findFirstByUserAndType(user, normalizedType)
                .orElseThrow(() -> new RuntimeException("Bâtiment non débloqué : " + buildingType));
        
        if (upgrade.getLevel() <= 0) {
            throw new RuntimeException("Bâtiment non débloqué : niveau requis");
        }

        slot.setBuildingType(normalizedType);
        
        LocalDateTime now = LocalDateTime.now();
        slot.setLastAutoBonusAt(now);
        
        if (config.getBoosts() != null) {
            long durationMs = config.getBoosts().getDurationMs();
            slot.setLastBoostAt(now.minus(java.time.Duration.ofMillis(durationMs + 1000)));
        } else {
            slot.setLastBoostAt(now);
        }

        slotRepository.save(slot);
        scoreboardService.pushScoreboard();

        log.info("Utilisateur {} a posé un {} sur le slot {}", username, buildingType, slotIndex);
        return getSlots(username);
    }

    @Transactional
    /* Utilistaion de l'IA pour l'aide à la realisation et surtout le debbugage */
    public List<Slot> activateBoost(String username, int slotIndex) {
        User user = userRepository.findByUsername(username).orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

        Slot slot = slotRepository.findByUserAndSlotIndex(user, slotIndex).orElseThrow(() -> new RuntimeException("Slot non trouvé"));

        if (!slot.isUnlocked() || slot.getBuildingType() == null) {
            throw new RuntimeException("Pas de bâtiment sur ce slot");
        }
        if (slot.isBroken()) {
            throw new IllegalArgumentException("Ce bâtiment est cassé et doit être réparé");
        }

        com.example.m1dwa.config.UpgradeDefinition config = gameConfigService.getUpgrades().get(slot.getBuildingType());
        if (config == null || config.getBoosts() == null) {
            throw new RuntimeException("Ce bâtiment ne supporte pas de boost");
        }

        Upgrade upgrade = upgradeRepository.findFirstByUserAndType(user, slot.getBuildingType())
                .orElseThrow(() -> new RuntimeException("Données d'amélioration introuvables"));

        LocalDateTime now = LocalDateTime.now();
        if (!isBoostReady(slot, config, upgrade, now)) {
            throw new RuntimeException("Le boost est encore en recharge.");
        }

        slot.setLastBoostAt(now);
        slotRepository.save(slot);

        log.info("Boost activé sur le slot {} (bâtiment: {}) pour {}", slotIndex, slot.getBuildingType(), username);
        return getSlots(username);
    }

    @Transactional
    /* Utilistaion de l'IA pour l'aide à la realisation et surtout le debbugage */
    public List<Slot> activateAllBoosts(String username) {
        User user = userRepository.findByUsername(username).orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));
        List<Slot> slots = getSlots(username);
        LocalDateTime now = LocalDateTime.now();
        int activatedCount = 0;

        for (Slot slot : slots) {
            if (!slot.isUnlocked() || slot.getBuildingType() == null || slot.isBroken()) continue;

            com.example.m1dwa.config.UpgradeDefinition config = gameConfigService.getUpgrades().get(slot.getBuildingType());
            if (config == null || config.getBoosts() == null) continue;

            Upgrade upgrade = upgradeRepository.findFirstByUserAndType(user, slot.getBuildingType()).orElse(null);
            if (upgrade == null) continue;

            if (isBoostReady(slot, config, upgrade, now)) {
                slot.setLastBoostAt(now);
                slotRepository.save(slot);
                activatedCount++;
            }
        }

        log.info("Utilisateur {} a activé {} boosts simultanément", username, activatedCount);
        return getSlots(username);
    }

    @Transactional
    /* Utilistaion de l'IA pour l'aide à la realisation et surtout le debbugage */
    public List<Slot> destroyBuilding(String username, int slotIndex) {
        User user = userRepository.findByUsername(username).orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));
        Slot slot = slotRepository.findByUserAndSlotIndex(user, slotIndex).orElseThrow(() -> new RuntimeException("Slot non trouvé"));

        if (slot.isBroken()) {
            throw new IllegalArgumentException("Impossible de détruire un bâtiment cassé : réparez-le d'abord");
        }

        structureRepository.findBySlot(slot).ifPresent(structure -> {
            Long structureId = structure.getId();
            Long slotId = slot.getId();
            structureRepository.delete(structure);
            sendAfterCommit("/topic/structures", Map.of(
                    "action", "DESTROYED",
                    "structureId", structureId,
                    "slotId", slotId != null ? slotId : -1L
            ));
        });

        slot.setBuildingType(null);
        slot.setLastBoostAt(null);
        slot.setLastAutoBonusAt(null);
        slot.setParcelPresent(false);
        slotRepository.save(slot);
        scoreboardService.pushScoreboard();

        log.info("Utilisateur {} a détruit le bâtiment sur le slot {}", username, slotIndex);
        return getSlots(username);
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

    @Transactional
    public List<Slot> repairSlot(String username, int slotIndex) {
        Wallet wallet = walletRepository.findByUserUsernameWithLock(username)
                .orElseThrow(() -> new IllegalArgumentException("Portefeuille non trouvé"));
        User user = wallet.getUser();

        Slot slot = slotRepository.findByUserAndSlotIndex(user, slotIndex)
                .orElseThrow(() -> new IllegalArgumentException("Slot non trouvé"));

        if (!slot.isUnlocked() || slot.getBuildingType() == null) {
            throw new IllegalArgumentException("Aucun bâtiment à réparer sur ce slot");
        }
        if (!slot.isBroken()) {
            throw new IllegalArgumentException("Ce bâtiment n'est pas cassé");
        }

        UpgradeDefinition config = gameConfigService.getUpgrades().get(slot.getBuildingType().toUpperCase());
        if (config == null) {
            throw new IllegalArgumentException("Configuration bâtiment introuvable : " + slot.getBuildingType());
        }

        long repairCost = Math.max(1L, config.getBasePrice() / 2L);
        int updated = walletRepository.decrementMoneys(user.getId(), repairCost);
        if (updated == 0) {
            throw new IllegalArgumentException("Solde insuffisant pour réparer (Coût : " + repairCost + ")");
        }

        slot.setBroken(false);
        slotRepository.save(slot);
        userStatsService.addMoneySpent(user, repairCost);
        scoreboardService.pushScoreboard();

        log.info("Utilisateur {} a réparé le slot {} ({}) pour {}", username, slotIndex, slot.getBuildingType(), repairCost);
        return getSlots(username);
    }

    @Transactional
    public List<Slot> setParcelState(String username, int slotIndex, boolean present) {
        User user = userRepository.findByUsername(username).orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));
        Slot slot = slotRepository.findByUserAndSlotIndex(user, slotIndex).orElseThrow(() -> new RuntimeException("Slot non trouvé"));

        if (slot.isBroken()) {
            throw new IllegalArgumentException("Ce bâtiment est cassé et ne peut pas produire de colis");
        }

        slot.setParcelPresent(present);
        slotRepository.save(slot);

        log.info("Colis sur le slot {} mis à jour: {} pour {}", slotIndex, present, username);
        return getSlots(username);
    }

    /* Utilistaion de l'IA pour l'aide à la realisation et surtout le debbugage */
    private boolean isBoostReady(Slot slot, UpgradeDefinition config, Upgrade upgrade, LocalDateTime now) {
        if (slot.getLastBoostAt() == null) return true;

        long baseCooldownMs = config.getBoosts().getCooldownMs();
        long reductionMs = 0;

        for (java.util.Map.Entry<String, UpgradeDefinition.SubUpgradeDefinition> entry : config.getUpgrades().entrySet()) {
            if (entry.getValue().getReductionPerLevelMs() != null) {
                reductionMs += (long) upgrade.getEfficiencyLevel() * entry.getValue().getReductionPerLevelMs();
            }
        }

        long finalCooldownMs = Math.max(1000, baseCooldownMs - reductionMs);
        long currentDurationMs = config.getBoosts().getDurationMs() + (long)(upgrade.getLevel() - 1) * config.getBoosts().getIncreaseDurationMs();
        long totalWaitMs = currentDurationMs + finalCooldownMs;

        LocalDateTime nextAvailable = slot.getLastBoostAt().plusNanos(totalWaitMs * 1_000_000L);
        return !now.isBefore(nextAvailable);
    }
}
