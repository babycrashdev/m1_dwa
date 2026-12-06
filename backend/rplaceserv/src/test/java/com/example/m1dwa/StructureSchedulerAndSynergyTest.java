package com.example.m1dwa;

import com.example.m1dwa.config.ClickerConfig;
import com.example.m1dwa.config.RPlaceConfig;
import com.example.m1dwa.config.UpgradeDefinition;
import com.example.m1dwa.dto.ClickerSyncRequest;
import com.example.m1dwa.dto.PlacePixelRequest;
import com.example.m1dwa.model.Biome;
import com.example.m1dwa.model.Pixel;
import com.example.m1dwa.model.Slot;
import com.example.m1dwa.model.Structure;
import com.example.m1dwa.model.Upgrade;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.BrushRepository;
import com.example.m1dwa.repository.ColorRepository;
import com.example.m1dwa.repository.PixelRepository;
import com.example.m1dwa.repository.SlotRepository;
import com.example.m1dwa.repository.StructureRepository;
import com.example.m1dwa.repository.UpgradeRepository;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.WalletRepository;
import com.example.m1dwa.service.ClickerService;
import com.example.m1dwa.service.GameConfigService;
import com.example.m1dwa.service.PixelService;
import com.example.m1dwa.service.ScoreboardService;
import com.example.m1dwa.service.StructureScheduler;
import com.example.m1dwa.service.UserStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StructureSchedulerAndSynergyTest {

    @Mock private StructureRepository structureRepository;
    @Mock private PixelRepository pixelRepository;
    @Mock private SlotRepository slotRepository;
    @Mock private UpgradeRepository upgradeRepository;
    @Mock private UserRepository userRepository;
    @Mock private WalletRepository walletRepository;
    @Mock private ColorRepository colorRepository;
    @Mock private BrushRepository brushRepository;
    @Mock private GameConfigService gameConfigService;
    @Mock private ScoreboardService scoreboardService;
    @Mock private UserStatsService userStatsService;
    @Mock private SimpMessagingTemplate messagingTemplate;

    @InjectMocks private PixelService pixelService;
    @InjectMocks private ClickerService clickerService;

    private User alice;
    private User bob;
    private Wallet aliceWallet;
    private RPlaceConfig rplaceConfig;
    private ClickerConfig clickerConfig;

    @BeforeEach
    void setUp() {
        alice = new User();
        alice.setId(1L);
        alice.setUsername("alice");

        bob = new User();
        bob.setId(2L);
        bob.setUsername("bob");

        aliceWallet = new Wallet();
        aliceWallet.setId(1L);
        aliceWallet.setUser(alice);
        aliceWallet.setMoneys(10_000L);

        rplaceConfig = new RPlaceConfig();
        rplaceConfig.setGridSize(100);
        rplaceConfig.setInitialPrice(10L);
        rplaceConfig.setPixelPriceIncrement(5L);

        clickerConfig = new ClickerConfig();
        clickerConfig.setSyncIntervalMs(10000L);
        clickerConfig.setBaseCarValue(1L);

        lenient().when(gameConfigService.getRplaceConfig()).thenReturn(rplaceConfig);
        lenient().when(gameConfigService.getClickerConfig()).thenReturn(clickerConfig);
        lenient().when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        lenient().when(walletRepository.findByUserUsernameWithLock("alice")).thenReturn(Optional.of(aliceWallet));
    }

    private Structure buildStructure(Long id, User owner, String type, int x, int y, int size, int hp, int maxHp, Slot slot) {
        Structure s = new Structure();
        s.setId(id);
        s.setOwner(owner);
        s.setBuildingType(type);
        s.setX(x);
        s.setY(y);
        s.setSize(size);
        s.setHp(hp);
        s.setMaxHp(maxHp);
        s.setSlot(slot);
        return s;
    }

    private List<Object[]> ownershipRowsWithEnemies(int size, User enemy, int enemyCount) {
        List<Object[]> rows = new ArrayList<>();
        // Perimeter around (10,10)-(12,12): top row (10..12, 9)
        for (int i = 0; i < enemyCount; i++) {
            rows.add(new Object[]{10 + i, 9, enemy.getId(), Boolean.FALSE});
        }
        return rows;
    }

    @Test
    void schedulerShouldDealDamageWhenSurroundedByAtLeastSizeEnemiesAndDestroyAtZeroHp() {
        Slot slot = new Slot();
        slot.setId(55L);
        slot.setUser(alice);
        slot.setBuildingType("GARAGE");
        slot.setBroken(false);

        Structure garage = buildStructure(77L, alice, "GARAGE", 10, 10, 3, 2, 10, slot);
        garage.setRegenToggle(true);

        StructureScheduler scheduler = new StructureScheduler(
                structureRepository, pixelRepository, slotRepository, gameConfigService, messagingTemplate);

        when(structureRepository.findAll()).thenReturn(List.of(garage));
        when(pixelRepository.findAllGridOwnership()).thenReturn(ownershipRowsWithEnemies(3, bob, 3)); // 3 >= size(3)

        // Tick 1: HP 2 -> 1 (UPDATED), regenToggle reset to false under siege
        scheduler.processStructuresTick();
        assertThat(garage.getHp()).isEqualTo(1);
        assertThat(garage.isRegenToggle()).isFalse();
        assertThat(slot.isBroken()).isFalse();
        verify(structureRepository).save(garage);
        verify(messagingTemplate).convertAndSend(eq("/topic/structures"), argThat((Object o) ->
                o instanceof Map<?, ?> m && "UPDATED".equals(m.get("action"))));

        // Tick 2: HP 1 -> 0 (DESTROYED + Slot.broken = true)
        scheduler.processStructuresTick();
        assertThat(slot.isBroken()).isTrue();
        verify(slotRepository).save(slot);
        verify(structureRepository).delete(garage);
        verify(messagingTemplate).convertAndSend(eq("/topic/structures"), argThat((Object o) ->
                o instanceof Map<?, ?> m && "DESTROYED".equals(m.get("action")) && Long.valueOf(77L).equals(m.get("structureId"))));
    }

    @Test
    void schedulerShouldCountMultiPlayerSiegeAcrossDifferentEnemies() {
        User charlie = new User();
        charlie.setId(3L);
        charlie.setUsername("charlie");

        Structure garage = buildStructure(79L, alice, "GARAGE", 10, 10, 3, 5, 10, null);
        StructureScheduler scheduler = new StructureScheduler(
                structureRepository, pixelRepository, slotRepository, gameConfigService, messagingTemplate);

        List<Object[]> mixedEnemies = List.of(
                new Object[]{10, 9, bob.getId(), Boolean.FALSE},
                new Object[]{11, 9, bob.getId(), Boolean.FALSE},
                new Object[]{12, 9, charlie.getId(), Boolean.FALSE}
        );

        when(structureRepository.findAll()).thenReturn(List.of(garage));
        when(pixelRepository.findAllGridOwnership()).thenReturn(mixedEnemies);

        scheduler.processStructuresTick();
        assertThat(garage.getHp()).isEqualTo(4);
    }

    @Test
    void schedulerShouldRegenerateOneHpEveryTwoTicksWhenUnderThreshold() {
        Slot slot = new Slot();
        slot.setId(56L);
        slot.setUser(alice);
        slot.setBuildingType("GARAGE");

        Structure garage = buildStructure(78L, alice, "GARAGE", 10, 10, 3, 5, 10, slot);

        StructureScheduler scheduler = new StructureScheduler(
                structureRepository, pixelRepository, slotRepository, gameConfigService, messagingTemplate);

        when(structureRepository.findAll()).thenReturn(List.of(garage));
        when(pixelRepository.findAllGridOwnership()).thenReturn(ownershipRowsWithEnemies(3, bob, 2)); // 2 < 3

        // Tick 1: regenToggle false -> true, HP stays 5
        scheduler.processStructuresTick();
        assertThat(garage.getHp()).isEqualTo(5);
        assertThat(garage.isRegenToggle()).isTrue();

        // Tick 2: regenToggle true -> false, HP increases 5 -> 6
        scheduler.processStructuresTick();
        assertThat(garage.getHp()).isEqualTo(6);
        assertThat(garage.isRegenToggle()).isFalse();
        verify(messagingTemplate, times(1)).convertAndSend(eq("/topic/structures"), argThat((Object o) ->
                o instanceof Map<?, ?> m && "UPDATED".equals(m.get("action"))));
    }

    @Test
    void schedulerShouldAutoExpandOnFactoryProcWithLockAndFreeDtoFlag() {
        Structure factory = buildStructure(90L, alice, "FACTORY", 10, 10, 5, 25, 25, null);

        StructureScheduler deterministicScheduler = new StructureScheduler(
                structureRepository, pixelRepository, slotRepository, gameConfigService, messagingTemplate) {
            @Override
            protected double nextRandomDouble() {
                return 0.0; // Guaranteed < 0.02
            }

            @Override
            protected int nextRandomInt(int bound) {
                return 0;
            }
        };

        // Alice owns (50,50); neighbors in grid exist with neutral (51,50)
        List<Object[]> ownershipRows = List.<Object[]>of(
                new Object[]{50, 50, alice.getId(), Boolean.TRUE}
        );
        Pixel target = new Pixel(51, 50, "#FFFFFF", Biome.PLAINE);

        when(structureRepository.findAll()).thenReturn(List.of(factory));
        when(pixelRepository.findAllGridOwnership()).thenReturn(ownershipRows);
        when(pixelRepository.findAllInAreaWithLock(51, 51, 50, 50)).thenReturn(List.of(target));

        deterministicScheduler.processStructuresTick();

        assertThat(target.getLastModifiedBy()).isEqualTo(alice);
        verify(pixelRepository).findAllInAreaWithLock(51, 51, 50, 50);
        verify(pixelRepository).save(target);
        verify(messagingTemplate).convertAndSend(eq("/topic/board"), argThat((Object o) ->
                o instanceof com.example.m1dwa.dto.PixelDTO dto
                        && dto.x() == 51
                        && dto.y() == 50
                        && dto.free()));
    }

    @Test
    void pixelServiceShouldBlockOverwriteOnStructureCellAndApplySynergyModifiers() {
        Structure garage = buildStructure(1L, alice, "GARAGE", 10, 10, 3, 10, 10, null);
        Structure affaires = buildStructure(2L, alice, "AFFAIRES", 20, 20, 7, 35, 35, null);
        Structure expedition = buildStructure(3L, bob, "EXPEDITION", 40, 40, 7, 50, 50, null);

        when(structureRepository.findAll()).thenReturn(List.of(garage, affaires, expedition));

        // 1) Refuse overwriting cell inside active structure
        assertThatThrownBy(() -> pixelService.placePixel(new PlacePixelRequest(11, 11, "#FF4500"), "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bâtiment actif");

        // 2) AFFAIRES (-30% + cancels MER x3) on (27, 20) within radius 9 of (20..26, 20..26)
        Pixel ownedNeighbor = new Pixel(26, 20, "#FF4500", Biome.PLAINE);
        ownedNeighbor.setLastModifiedBy(alice);
        Pixel seaNearAffaires = new Pixel(27, 20, "#FFFFFF", Biome.MER);
        seaNearAffaires.setPrice(100L);

        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(true);
        when(pixelRepository.findOwnedInArea(alice, 26, 28, 19, 21)).thenReturn(List.of(ownedNeighbor));
        when(pixelRepository.findAllInAreaWithLock(27, 27, 20, 20)).thenReturn(List.of(seaNearAffaires));
        when(walletRepository.decrementMoneys(1L, 70L)).thenReturn(1); // 100 * 1 (MER canceled) * 0.70 = 70

        pixelService.placePixel(new PlacePixelRequest(27, 20, "#FF4500"), "alice");
        verify(walletRepository).decrementMoneys(1L, 70L);

        // 3) EXPEDITION enemy x2 when alice captures bob's pixel at (47, 40) within radius 10 of bob's Expedition
        Pixel bobsOwnedNeighbor = new Pixel(46, 40, "#FF4500", Biome.PLAINE);
        bobsOwnedNeighbor.setLastModifiedBy(alice);
        Pixel bobsTarget = new Pixel(47, 40, "#3690EA", Biome.PLAINE);
        bobsTarget.setLastModifiedBy(bob);
        bobsTarget.setPrice(50L);

        when(pixelRepository.findOwnedInArea(alice, 46, 48, 39, 41)).thenReturn(List.of(bobsOwnedNeighbor));
        when(pixelRepository.findAllInAreaWithLock(47, 47, 40, 40)).thenReturn(List.of(bobsTarget));
        when(walletRepository.decrementMoneys(1L, 100L)).thenReturn(1); // 50 * 2.0 = 100

        pixelService.placePixel(new PlacePixelRequest(47, 40, "#FF4500"), "alice");
        verify(walletRepository).decrementMoneys(1L, 100L);
    }

    @Test
    void pixelServiceShouldReduceCooldownWithCarrossierFloor400Ms() {
        alice.setLastPixelPlacedAt(LocalDateTime.now().minusNanos(500_000_000L)); // 500ms ago

        // With 3 active CARROSSIER: cooldown = max(400, 1000 - 600) = 400ms -> 500ms ago is allowed!
        List<Structure> carrossiers = List.of(
                buildStructure(1L, alice, "CARROSSIER", 0, 0, 3, 15, 15, null),
                buildStructure(2L, alice, "CARROSSIER", 4, 0, 3, 15, 15, null),
                buildStructure(3L, alice, "CARROSSIER", 8, 0, 3, 15, 15, null)
        );
        when(structureRepository.findAll()).thenReturn(carrossiers);
        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(false);
        when(pixelRepository.findByIsCapitalTrue()).thenReturn(List.of());
        when(pixelRepository.findAllInAreaWithLock(50, 50, 50, 50))
                .thenReturn(List.of(new Pixel(50, 50, "#FFFFFF", Biome.PLAINE)));
        when(walletRepository.decrementMoneys(1L, 10L)).thenReturn(1);

        var res = pixelService.placePixel(new PlacePixelRequest(50, 50, "#FF4500"), "alice");
        assertThat(res).isNotNull();
    }

    @Test
    void clickerServiceShouldIgnoreBrokenSlotsAndApplyEntrepotBonus() {
        Upgrade garageUpg = new Upgrade();
        garageUpg.setUser(alice);
        garageUpg.setType("GARAGE");
        garageUpg.setLevel(1);

        UpgradeDefinition garageDef = new UpgradeDefinition();
        garageDef.setCategory("BUILDING");
        garageDef.setBonusValueBonus(100L);

        Slot healthy = new Slot();
        healthy.setUnlocked(true);
        healthy.setBroken(false);
        healthy.setBuildingType("GARAGE");

        Slot broken = new Slot();
        broken.setUnlocked(true);
        broken.setBroken(true);
        broken.setBuildingType("GARAGE");

        when(gameConfigService.getUpgrades()).thenReturn(Map.of("GARAGE", garageDef));

        long clickValue = clickerService.calculateTotalClickValue(List.of(garageUpg), List.of(healthy, broken));
        assertThat(clickValue).isEqualTo(101L); // baseCarValue(1) + 100 from healthy only (broken ignored)

        // With 2 deployed ENTREPOT (+20%): over 10s, baseCarValue=1 => 15 * 1 * 10 * 1.2 = 180; 1.2x tolerance = 216
        // With 0 ENTREPOT, max=150 (1.2x = 180) -> 200 would fail; with 2 ENTREPOT, 200 succeeds!
        alice.setLastClickerSyncAt(LocalDateTime.now().minusSeconds(10));
        when(upgradeRepository.findByUser(alice)).thenReturn(List.of());
        when(slotRepository.findByUserOrderBySlotIndexAsc(alice)).thenReturn(List.of());
        when(structureRepository.countByOwnerAndBuildingType(alice, "ENTREPOT")).thenReturn(2L);

        clickerService.syncMoneys("alice", new ClickerSyncRequest(200L, 10L, 5L));
        verify(walletRepository).incrementMoneys(1L, 200L);
    }

    @Test
    void pixelServiceShouldApplyGarageDiscountAndConcessionPenalty() {
        Structure garage = buildStructure(10L, alice, "GARAGE", 10, 10, 3, 10, 10, null);
        Structure concession = buildStructure(11L, bob, "CONCESSION", 60, 60, 5, 30, 30, null);

        when(structureRepository.findAll()).thenReturn(List.of(garage, concession));
        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(true);

        // GARAGE -15% on (15, 10) within radius 5 of (10..12, 10..12)
        Pixel ownedNearGarage = new Pixel(14, 10, "#FF4500", Biome.PLAINE);
        ownedNearGarage.setLastModifiedBy(alice);
        Pixel targetNearGarage = new Pixel(15, 10, "#FFFFFF", Biome.PLAINE);
        targetNearGarage.setPrice(100L);

        when(pixelRepository.findOwnedInArea(alice, 14, 16, 9, 11)).thenReturn(List.of(ownedNearGarage));
        when(pixelRepository.findAllInAreaWithLock(15, 15, 10, 10)).thenReturn(List.of(targetNearGarage));
        when(walletRepository.decrementMoneys(1L, 85L)).thenReturn(1);

        pixelService.placePixel(new PlacePixelRequest(15, 10, "#FF4500"), "alice");
        verify(walletRepository).decrementMoneys(1L, 85L);

        // CONCESSION enemy x1.5 on (66, 60) owned by bob within radius 7 of (60..64, 60..64)
        Pixel ownedNearConcession = new Pixel(65, 60, "#FF4500", Biome.PLAINE);
        ownedNearConcession.setLastModifiedBy(alice);
        Pixel bobNearConcession = new Pixel(66, 60, "#3690EA", Biome.PLAINE);
        bobNearConcession.setLastModifiedBy(bob);
        bobNearConcession.setPrice(100L);

        when(pixelRepository.findOwnedInArea(alice, 65, 67, 59, 61)).thenReturn(List.of(ownedNearConcession));
        when(pixelRepository.findAllInAreaWithLock(66, 66, 60, 60)).thenReturn(List.of(bobNearConcession));
        when(walletRepository.decrementMoneys(1L, 150L)).thenReturn(1);

        pixelService.placePixel(new PlacePixelRequest(66, 60, "#FF4500"), "alice");
        verify(walletRepository).decrementMoneys(1L, 150L);
    }
}
