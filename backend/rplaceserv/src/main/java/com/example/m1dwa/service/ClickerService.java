package com.example.m1dwa.service;

import com.example.m1dwa.config.UpgradeDefinition;
import com.example.m1dwa.dto.ClickerStateDTO;
import com.example.m1dwa.dto.ClickerSyncRequest;
import com.example.m1dwa.model.Upgrade;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.model.Slot;
import com.example.m1dwa.repository.SlotRepository;
import com.example.m1dwa.repository.StructureRepository;
import com.example.m1dwa.repository.UpgradeRepository;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.time.Duration;

@Service
@RequiredArgsConstructor
@Slf4j
public class ClickerService {

    private final UpgradeRepository upgradeRepository;
    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final SlotRepository slotRepository;
    private final StructureRepository structureRepository;
    private final GameConfigService gameConfigService;
    private final ScoreboardService scoreboardService;
    private final UserStatsService userStatsService;
    private final ConcurrentHashMap<Long, Double> burstCreditByUserId = new ConcurrentHashMap<>();

    /* Utilistaion de l'IA pour l'aide à la realisation et surtout le debbugage */
    public ClickerStateDTO getClickerState(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));
        
        List<Upgrade> upgrades = upgradeRepository.findByUser(user);
        Map<String, Object> levelsMap = new HashMap<>();
        
        for (Upgrade u : upgrades) {
            Map<String, Object> details = new HashMap<>();
            details.put("level", u.getLevel());
            details.put("efficiency", u.getEfficiencyLevel());
            details.put("production", u.getProductionLevel());
            
            levelsMap.put(u.getType(), details);
        }
        
        return new ClickerStateDTO(
            user.getWallet().getMoneys(),
            levelsMap
        );
    }

    @Transactional
    public ClickerStateDTO upgrade(String username, String upgradeType, String subType) {
        if (upgradeType == null || upgradeType.isBlank() || subType == null || subType.isBlank()) {
            throw new IllegalArgumentException("Type et sous-type d'upgrade requis");
        }

        Wallet wallet = walletRepository.findByUserUsernameWithLock(username)
                .orElseThrow(() -> new RuntimeException("Portefeuille non trouvé"));
        
        User user = wallet.getUser();

        String normalizedType = upgradeType.trim().toUpperCase();
        UpgradeDefinition config = gameConfigService.getUpgrades().get(normalizedType);
        if (config == null) throw new IllegalArgumentException("Type d'upgrade inconnu: " + upgradeType);

        Upgrade upgrade = getOrCreateUpgrade(user, normalizedType);

        long price = 0;
        int currentLevel = 0;

        if ("main".equals(subType)) {
            currentLevel = upgrade.getLevel();
            // Equation de prix level-up: Prix = Prix_Base * (Multiplicateur_Prix ^ Level)
            price = (long) (config.getBasePrice() * Math.pow(config.getPriceMultiplier(), currentLevel));
        } else {
            UpgradeDefinition.SubUpgradeDefinition subConfig = config.getUpgrades().get(subType);
            if (subConfig == null) throw new RuntimeException("Sous-type d'upgrade inconnu: " + subType);
            
            if ("efficiency".equals(subType) || "time".equals(subType) || subConfig.getReductionPerLevelMs() != null) {
                currentLevel = upgrade.getEfficiencyLevel();
            } else if ("production".equals(subType) || subConfig.getIncreasePerLevel() != null) {
                currentLevel = upgrade.getProductionLevel();
            }
            price = (long) (subConfig.getBasePrice() * Math.pow(subConfig.getPriceMultiplier(), currentLevel));
        }

        int updated = walletRepository.decrementMoneys(user.getId(), price);

        if (updated == 0) {
            throw new RuntimeException("Solde insuffisant (concurrence détectée)");
        }


        if ("main".equals(subType)) {
            upgrade.setLevel(currentLevel + 1);
        } else {
            UpgradeDefinition.SubUpgradeDefinition subConfig = config.getUpgrades().get(subType);
            if ("efficiency".equals(subType) || "time".equals(subType) || (subConfig != null && subConfig.getReductionPerLevelMs() != null)) {
                upgrade.setEfficiencyLevel(currentLevel + 1);
            } else if ("production".equals(subType) || (subConfig != null && subConfig.getIncreasePerLevel() != null)) {
                upgrade.setProductionLevel(currentLevel + 1);
            }
        }
        upgradeRepository.save(upgrade);
        userStatsService.addMoneySpent(user, price);
        scoreboardService.pushScoreboard();


        log.info("Utilisateur {} a acheté l'upgrade {}/{} pour {}", username, upgradeType, subType, price);
        
        return getClickerState(username);
    }

    /* Utilistaion de l'IA pour l'aide a la realisation et surtout le debbugage */
    @Transactional
    public void syncMoneys(String username, ClickerSyncRequest request) {
        if (request == null || request.amount() < 0 || request.clicks() < 0 || request.parcels() < 0) {
            throw new IllegalArgumentException("Les valeurs de synchronisation ne peuvent pas être négatives");
        }

       Wallet wallet = walletRepository.findByUserUsernameWithLock(username)
             .orElse(null);

        if (wallet == null) {
            log.warn("Sync ignoré pour {} : wallet non encore créé", username);
            return;
        }
        
        User user = wallet.getUser();
        long amount = request.amount();

        
        LocalDateTime now = LocalDateTime.now();
        if (user.getLastClickerSyncAt() == null) {
            user.setLastClickerSyncAt(now.minusSeconds(gameConfigService.getClickerConfig().getSyncIntervalMs() / 1000 + 1));
        }
        
        double secondsElapsed = Duration.between(user.getLastClickerSyncAt(), now).toMillis() / 1000.0;
        if (secondsElapsed < 1.0) {
            log.warn("Synchronisation trop fréquente pour {} ({} s)", username, secondsElapsed);
            throw new IllegalArgumentException("Synchronisation trop fréquente (délai minimum 1s)");
        }

        SyncAllowance allowance = computeSyncAllowance(user);
        double previousCredit = Math.min(allowance.maxBurstBuffer(),
                burstCreditByUserId.getOrDefault(user.getId(), allowance.maxBurstBuffer()));
        double earnedInWindow = allowance.steadyRatePerSec() * secondsElapsed;
        long maxPossible = (long) Math.ceil(previousCredit + earnedInWindow);
        
        if (amount > maxPossible * 1.2) {
            log.warn("Tentative de triche détectée pour {} : {} moneys demandés, max possible {}", username, amount, maxPossible);
            throw new IllegalArgumentException("Montant de synchronisation invalide (trop élevé)");
        }

        double remainingCredit = Math.min(allowance.maxBurstBuffer(),
                Math.max(0.0, previousCredit + earnedInWindow - amount));
        burstCreditByUserId.put(user.getId(), remainingCredit);
        
        walletRepository.incrementMoneys(user.getId(), amount);
        userStatsService.addClickerStats(user, amount, request.clicks(), request.parcels());
        scoreboardService.pushScoreboard();
        userRepository.updateLastClickerSyncAt(username, now);
        
        log.debug("Synchronisation validée de {} moneys pour {} (Max théorique : {})", amount, username, maxPossible);
    }

    public double getPassiveIncome(User user) {
        List<Upgrade> upgrades = upgradeRepository.findByUser(user);
        return calculatePassiveIncome(upgrades);
    }

    /* Utilistaion de l'IA pour l'aide à la realisation et surtout le debbugage */
    public double calculatePassiveIncome(List<Upgrade> upgrades) {
        Map<String, UpgradeDefinition> configMap = gameConfigService.getUpgrades();
        double passiveIncomePerSec = 0;
        for (Upgrade u : upgrades) {
            UpgradeDefinition def = configMap.get(u.getType());
            if (def == null || !"WORKER".equals(def.getCategory())) continue;

            double prod = def.getBaseProduction() + (u.getProductionLevel() * (def.getUpgrades().containsKey("production") ? def.getUpgrades().get("production").getIncreasePerLevel() : 0));
            double intervalSec = (def.getBaseIntervalMs() - (u.getEfficiencyLevel() * (def.getUpgrades().containsKey("efficiency") ? def.getUpgrades().get("efficiency").getReductionPerLevelMs() : 0))) / 1000.0;
            if (intervalSec < 0.1) intervalSec = 0.1;
            passiveIncomePerSec += (u.getLevel() * prod) / intervalSec;
        }
        return passiveIncomePerSec;
    }

    public long getTotalClickValue(User user) {
        List<Upgrade> upgrades = upgradeRepository.findByUser(user);
        List<Slot> slots = slotRepository.findByUserOrderBySlotIndexAsc(user);
        return calculateTotalClickValue(upgrades, slots);
    }

    /* Utilistaion de l'IA pour l'aide à la realisation et surtout le debbugage */
    public long calculateTotalClickValue(List<Upgrade> upgrades, List<Slot> slots) {
        Map<String, UpgradeDefinition> configMap = gameConfigService.getUpgrades();
        long maxCarValue = gameConfigService.getClickerConfig().getBaseCarValue();
        for (Slot slot : slots) {
            if (!slot.isUnlocked() || slot.isBroken() || slot.getBuildingType() == null) continue;

            String type = slot.getBuildingType();
            UpgradeDefinition def = configMap.get(type);
            if (def == null || !"BUILDING".equals(def.getCategory())) continue;

            final String finalType = type;
            Upgrade upgrade = upgrades.stream()
                    .filter(u -> u.getType().equals(finalType))
                    .findFirst()
                    .orElse(null);

            if (upgrade != null && upgrade.getLevel() > 0) {
                maxCarValue += def.getBonusValueBonus();
            }
        }
        return maxCarValue;
    }

    private record SyncAllowance(double steadyRatePerSec, double maxBurstBuffer) {}

    private SyncAllowance computeSyncAllowance(User user) {
        List<Upgrade> upgrades = upgradeRepository.findByUser(user);
        List<Slot> slots = slotRepository.findByUserOrderBySlotIndexAsc(user);
        Map<String, UpgradeDefinition> configMap = gameConfigService.getUpgrades();

        double workerWeightPerSec = 0;
        double workerBurstWeight = 0;
        for (Upgrade u : upgrades) {
            if (u.getLevel() <= 0) continue;
            UpgradeDefinition def = configMap.get(u.getType());
            if (def == null || !"WORKER".equals(def.getCategory())) continue;

            double prod = def.getBaseProduction() + (u.getProductionLevel() * (def.getUpgrades().containsKey("production") ? def.getUpgrades().get("production").getIncreasePerLevel() : 0));
            double intervalSec = (def.getBaseIntervalMs() - (u.getEfficiencyLevel() * (def.getUpgrades().containsKey("efficiency") ? def.getUpgrades().get("efficiency").getReductionPerLevelMs() : 0))) / 1000.0;
            if (intervalSec < 0.1) intervalSec = 0.1;

            workerWeightPerSec += (u.getLevel() * prod) / intervalSec;
            workerBurstWeight += u.getLevel() * prod;
        }

        long baseCarValue = gameConfigService.getClickerConfig().getBaseCarValue();
        long maxCarValue = calculateTotalClickValue(upgrades, slots);
        long buildingBonusSum = Math.max(0L, maxCarValue - baseCarValue);

        long deployedEntrepots = structureRepository.countByOwnerAndBuildingType(user, "ENTREPOT");
        double entrepotMultiplier = 1.0 + (0.10 * deployedEntrepots);

        double maxValuePerWeight = (maxCarValue * entrepotMultiplier) + buildingBonusSum;
        double steadyRatePerSec = (workerWeightPerSec + 15.0) * maxValuePerWeight;
        double maxBurstBuffer = workerBurstWeight * maxValuePerWeight;

        return new SyncAllowance(steadyRatePerSec, maxBurstBuffer);
    }

    private Upgrade getOrCreateUpgrade(User user, String type) {
        return upgradeRepository.findFirstByUserAndType(user, type)
                .orElseGet(() -> {
                    Upgrade newUpgrade = new Upgrade();
                    newUpgrade.setUser(user);
                    newUpgrade.setType(type);
                    newUpgrade.setLevel(0);
                    newUpgrade.setEfficiencyLevel(0);
                    newUpgrade.setProductionLevel(0);
                    return upgradeRepository.save(newUpgrade);
                });
    }
}
