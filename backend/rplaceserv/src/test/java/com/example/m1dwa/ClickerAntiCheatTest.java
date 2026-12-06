package com.example.m1dwa;

import com.example.m1dwa.config.ClickerConfig;
import com.example.m1dwa.config.UpgradeDefinition;
import com.example.m1dwa.controller.ClickerController;
import com.example.m1dwa.dto.ClickerSyncRequest;
import com.example.m1dwa.model.Slot;
import com.example.m1dwa.model.Upgrade;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.SlotRepository;
import com.example.m1dwa.repository.StructureRepository;
import com.example.m1dwa.repository.UpgradeRepository;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.WalletRepository;
import com.example.m1dwa.service.ClickerService;
import com.example.m1dwa.service.GameConfigService;
import com.example.m1dwa.service.ScoreboardService;
import com.example.m1dwa.service.UserStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClickerAntiCheatTest {

    @Mock private UpgradeRepository upgradeRepository;
    @Mock private UserRepository userRepository;
    @Mock private WalletRepository walletRepository;
    @Mock private SlotRepository slotRepository;
    @Mock private StructureRepository structureRepository;
    @Mock private GameConfigService gameConfigService;
    @Mock private ScoreboardService scoreboardService;
    @Mock private UserStatsService userStatsService;

    @InjectMocks
    private ClickerService clickerService;

    private ClickerController clickerController;
    private User player;
    private Wallet wallet;
    private ClickerConfig clickerConfig;

    @BeforeEach
    void setUp() {
        clickerController = new ClickerController(clickerService, gameConfigService);

        player = new User();
        player.setId(1L);
        player.setUsername("bob");
        player.setLastClickerSyncAt(LocalDateTime.now().minusSeconds(10));

        wallet = new Wallet();
        wallet.setId(1L);
        wallet.setUser(player);
        wallet.setMoneys(100L);

        clickerConfig = new ClickerConfig();
        clickerConfig.setSyncIntervalMs(10000L);
        clickerConfig.setBaseCarValue(1L);
    }

    @Test
    void controllerShouldRejectNegativeSyncValues() {
        Authentication auth = mock(Authentication.class);

        ResponseEntity<?> negAmount = clickerController.syncMoneys(new ClickerSyncRequest(-50, 5, 1), auth);
        ResponseEntity<?> negClicks = clickerController.syncMoneys(new ClickerSyncRequest(10, -1, 1), auth);
        ResponseEntity<?> negParcels = clickerController.syncMoneys(new ClickerSyncRequest(10, 1, -3), auth);

        assertThat(negAmount.getStatusCode().value()).isEqualTo(400);
        assertThat(negClicks.getStatusCode().value()).isEqualTo(400);
        assertThat(negParcels.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void serviceShouldRejectNegativeValues() {
        assertThatThrownBy(() -> clickerService.syncMoneys("bob", new ClickerSyncRequest(-10, 1, 1)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(walletRepository, never()).incrementMoneys(anyLong(), anyLong());
    }

    @Test
    void serviceShouldRejectExcessiveGainAboveCap() {
        when(walletRepository.findByUserUsernameWithLock("bob")).thenReturn(Optional.of(wallet));
        when(upgradeRepository.findByUser(player)).thenReturn(Collections.emptyList());
        when(slotRepository.findByUserOrderBySlotIndexAsc(player)).thenReturn(Collections.emptyList());
        when(gameConfigService.getUpgrades()).thenReturn(Map.of());
        when(gameConfigService.getClickerConfig()).thenReturn(clickerConfig);

        // Over ~10s with baseCarValue=1 and 0 workers, maxPossible ~ 150, 1.2x ~ 180
        assertThatThrownBy(() -> clickerService.syncMoneys("bob", new ClickerSyncRequest(1_000_000L, 10, 10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("invalide");

        verify(walletRepository, never()).incrementMoneys(anyLong(), anyLong());
    }

    @Test
    void serviceShouldAcceptLegitimateGainWithinCap() {
        when(walletRepository.findByUserUsernameWithLock("bob")).thenReturn(Optional.of(wallet));
        when(upgradeRepository.findByUser(player)).thenReturn(Collections.emptyList());
        when(slotRepository.findByUserOrderBySlotIndexAsc(player)).thenReturn(Collections.emptyList());
        when(gameConfigService.getUpgrades()).thenReturn(Map.of());
        when(gameConfigService.getClickerConfig()).thenReturn(clickerConfig);

        clickerService.syncMoneys("bob", new ClickerSyncRequest(50L, 10L, 5L));

        verify(walletRepository).incrementMoneys(1L, 50L);
        verify(userStatsService).addClickerStats(player, 50L, 10L, 5L);
        verify(scoreboardService).pushScoreboard();
        verify(userRepository).updateLastClickerSyncAt(eq("bob"), any(LocalDateTime.class));
    }

    private UpgradeDefinition workerDef(String category, long baseProduction, long baseIntervalMs) {
        UpgradeDefinition def = new UpgradeDefinition();
        def.setCategory(category);
        def.setBaseProduction(baseProduction);
        def.setBaseIntervalMs(baseIntervalMs);
        def.setUpgrades(Map.of());
        return def;
    }

    private UpgradeDefinition buildingDef(long bonusValueBonus) {
        UpgradeDefinition def = new UpgradeDefinition();
        def.setCategory("BUILDING");
        def.setBonusValueBonus(bonusValueBonus);
        def.setUpgrades(Map.of());
        return def;
    }

    @Test
    void serviceShouldAcceptWorkerPlusBuildingAndInFlightParcelGain() {
        player.setLastClickerSyncAt(LocalDateTime.now().minusSeconds(4));

        Upgrade robotUpgrade = new Upgrade();
        robotUpgrade.setUser(player);
        robotUpgrade.setType("ROBOT");
        robotUpgrade.setLevel(1);

        Upgrade garageUpgrade = new Upgrade();
        garageUpgrade.setUser(player);
        garageUpgrade.setType("GARAGE");
        garageUpgrade.setLevel(1);

        Slot garageSlot = new Slot();
        garageSlot.setUser(player);
        garageSlot.setSlotIndex(0);
        garageSlot.setUnlocked(true);
        garageSlot.setBroken(false);
        garageSlot.setBuildingType("GARAGE");

        when(walletRepository.findByUserUsernameWithLock("bob")).thenReturn(Optional.of(wallet));
        when(upgradeRepository.findByUser(player)).thenReturn(List.of(robotUpgrade, garageUpgrade));
        when(slotRepository.findByUserOrderBySlotIndexAsc(player)).thenReturn(List.of(garageSlot));
        when(gameConfigService.getUpgrades()).thenReturn(Map.of(
                "ROBOT", workerDef("WORKER", 1800, 8000L),
                "GARAGE", buildingDef(5L)
        ));
        when(gameConfigService.getClickerConfig()).thenReturn(clickerConfig);

        // 1800 * (baseCarValue=1 + launchBonus=5 + collectedParcel=5) = 19_800
        clickerService.syncMoneys("bob", new ClickerSyncRequest(19_800L, 0L, 1800L));

        verify(walletRepository).incrementMoneys(1L, 19_800L);
        verify(userStatsService).addClickerStats(player, 19_800L, 0L, 1800L);
    }

    @Test
    void serviceShouldAcceptLongCycleWorkerBurstIn4sWindow() {
        player.setLastClickerSyncAt(LocalDateTime.now().minusSeconds(4));

        Upgrade teleporterUpgrade = new Upgrade();
        teleporterUpgrade.setUser(player);
        teleporterUpgrade.setType("TELEPORTER");
        teleporterUpgrade.setLevel(1);

        when(walletRepository.findByUserUsernameWithLock("bob")).thenReturn(Optional.of(wallet));
        when(upgradeRepository.findByUser(player)).thenReturn(List.of(teleporterUpgrade));
        when(slotRepository.findByUserOrderBySlotIndexAsc(player)).thenReturn(Collections.emptyList());
        when(gameConfigService.getUpgrades()).thenReturn(Map.of(
                "TELEPORTER", workerDef("WORKER", 500_000, 15_000L)
        ));
        when(gameConfigService.getClickerConfig()).thenReturn(clickerConfig);

        clickerService.syncMoneys("bob", new ClickerSyncRequest(500_000L, 0L, 500_000L));

        verify(walletRepository).incrementMoneys(1L, 500_000L);
    }

    @Test
    void serviceShouldStillRejectCheatingWithWorkersAndBuildings() {
        player.setLastClickerSyncAt(LocalDateTime.now().minusSeconds(4));

        Upgrade robotUpgrade = new Upgrade();
        robotUpgrade.setUser(player);
        robotUpgrade.setType("ROBOT");
        robotUpgrade.setLevel(1);

        Upgrade garageUpgrade = new Upgrade();
        garageUpgrade.setUser(player);
        garageUpgrade.setType("GARAGE");
        garageUpgrade.setLevel(1);

        Slot garageSlot = new Slot();
        garageSlot.setUser(player);
        garageSlot.setSlotIndex(0);
        garageSlot.setUnlocked(true);
        garageSlot.setBroken(false);
        garageSlot.setBuildingType("GARAGE");

        when(walletRepository.findByUserUsernameWithLock("bob")).thenReturn(Optional.of(wallet));
        when(upgradeRepository.findByUser(player)).thenReturn(List.of(robotUpgrade, garageUpgrade));
        when(slotRepository.findByUserOrderBySlotIndexAsc(player)).thenReturn(List.of(garageSlot));
        when(gameConfigService.getUpgrades()).thenReturn(Map.of(
                "ROBOT", workerDef("WORKER", 1800, 8000L),
                "GARAGE", buildingDef(5L)
        ));
        when(gameConfigService.getClickerConfig()).thenReturn(clickerConfig);

        assertThatThrownBy(() -> clickerService.syncMoneys("bob", new ClickerSyncRequest(500_000L, 0L, 1800L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("invalide");

        verify(walletRepository, never()).incrementMoneys(anyLong(), anyLong());
    }

    @Test
    void serviceShouldRejectRapidSyncSpamUnder1Second() {
        player.setLastClickerSyncAt(LocalDateTime.now().minusNanos(100_000_000L)); // 100ms ago

        when(walletRepository.findByUserUsernameWithLock("bob")).thenReturn(Optional.of(wallet));

        assertThatThrownBy(() -> clickerService.syncMoneys("bob", new ClickerSyncRequest(10L, 1L, 1L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fréquente");

        verify(walletRepository, never()).incrementMoneys(anyLong(), anyLong());
    }

    @Test
    void serviceShouldRejectRepeatedTeleporterBurstInTokenBucket() {
        player.setLastClickerSyncAt(LocalDateTime.now().minusSeconds(4));

        Upgrade teleporterUpgrade = new Upgrade();
        teleporterUpgrade.setUser(player);
        teleporterUpgrade.setType("TELEPORTER");
        teleporterUpgrade.setLevel(1);

        when(walletRepository.findByUserUsernameWithLock("bob")).thenReturn(Optional.of(wallet));
        when(upgradeRepository.findByUser(player)).thenReturn(List.of(teleporterUpgrade));
        when(slotRepository.findByUserOrderBySlotIndexAsc(player)).thenReturn(Collections.emptyList());
        when(gameConfigService.getUpgrades()).thenReturn(Map.of(
                "TELEPORTER", workerDef("WORKER", 500_000, 15_000L)
        ));
        when(gameConfigService.getClickerConfig()).thenReturn(clickerConfig);

        // First burst uses initial bucket credit
        clickerService.syncMoneys("bob", new ClickerSyncRequest(500_000L, 0L, 500_000L));

        // 1.5s later, steady rate = (500_000/15 + 15) * 1 ~= 33_348.33/s -> max ~ 50k (+ 20% = 60k)
        player.setLastClickerSyncAt(LocalDateTime.now().minusNanos(1_500_000_000L));
        assertThatThrownBy(() -> clickerService.syncMoneys("bob", new ClickerSyncRequest(500_000L, 0L, 500_000L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("invalide");

        verify(walletRepository, times(1)).incrementMoneys(1L, 500_000L);
    }
}
