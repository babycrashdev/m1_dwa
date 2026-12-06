package com.example.m1dwa;

import com.example.m1dwa.config.RPlaceConfig;
import com.example.m1dwa.config.UpgradeDefinition;
import com.example.m1dwa.dto.StructureDTO;
import com.example.m1dwa.model.Biome;
import com.example.m1dwa.model.Pixel;
import com.example.m1dwa.model.Slot;
import com.example.m1dwa.model.Structure;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.PixelRepository;
import com.example.m1dwa.repository.SlotRepository;
import com.example.m1dwa.repository.StructureRepository;
import com.example.m1dwa.repository.UpgradeRepository;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.WalletRepository;
import com.example.m1dwa.service.GameConfigService;
import com.example.m1dwa.service.ScoreboardService;
import com.example.m1dwa.service.SlotService;
import com.example.m1dwa.service.StructureService;
import com.example.m1dwa.service.UserStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StructureServiceTest {

    @Mock private StructureRepository structureRepository;
    @Mock private SlotRepository slotRepository;
    @Mock private UserRepository userRepository;
    @Mock private PixelRepository pixelRepository;
    @Mock private WalletRepository walletRepository;
    @Mock private UpgradeRepository upgradeRepository;
    @Mock private GameConfigService gameConfigService;
    @Mock private ScoreboardService scoreboardService;
    @Mock private UserStatsService userStatsService;
    @Mock private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private StructureService structureService;

    @InjectMocks
    private SlotService slotService;

    private User alice;
    private User bob;
    private Wallet aliceWallet;
    private Slot slot;
    private RPlaceConfig rplaceConfig;
    private UpgradeDefinition garageDef;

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
        aliceWallet.setMoneys(5000L);

        slot = new Slot();
        slot.setId(10L);
        slot.setUser(alice);
        slot.setSlotIndex(0);
        slot.setUnlocked(true);
        slot.setBuildingType("GARAGE");
        slot.setBroken(false);

        rplaceConfig = new RPlaceConfig();
        rplaceConfig.setGridSize(100);

        garageDef = new UpgradeDefinition();
        garageDef.setCategory("BUILDING");
        garageDef.setSize(3);
        garageDef.setMaxHp(10);
        garageDef.setEffectRadius(5);
        garageDef.setBasePrice(1000L);

        lenient().when(gameConfigService.getRplaceConfig()).thenReturn(rplaceConfig);
        lenient().when(gameConfigService.getUpgrades()).thenReturn(Map.of("GARAGE", garageDef));
        lenient().when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        lenient().when(slotRepository.findByUserAndSlotIndex(alice, 0)).thenReturn(Optional.of(slot));
    }

    private List<Pixel> buildOwnedArea(int startX, int startY, int size, User owner) {
        List<Pixel> list = new ArrayList<>();
        for (int x = startX; x < startX + size; x++) {
            for (int y = startY; y < startY + size; y++) {
                Pixel p = new Pixel(x, y, "#FF4500", Biome.PLAINE);
                p.setLastModifiedBy(owner);
                list.add(p);
            }
        }
        return list;
    }

    @Test
    void deployShouldSucceedWhenAreaOwnedFreeAndNoCapital() {
        List<Pixel> owned3x3 = buildOwnedArea(10, 10, 3, alice);
        when(structureRepository.existsBySlot(slot)).thenReturn(false);
        when(pixelRepository.findAllInAreaWithLock(10, 12, 10, 12)).thenReturn(owned3x3);
        when(structureRepository.findOverlapping(10, 13, 10, 13)).thenReturn(List.of());
        when(structureRepository.save(any(Structure.class))).thenAnswer(inv -> {
            Structure s = inv.getArgument(0);
            s.setId(99L);
            return s;
        });

        StructureDTO dto = structureService.deployStructure("alice", 0, 10, 10);

        assertThat(dto.id()).isEqualTo(99L);
        assertThat(dto.ownerName()).isEqualTo("alice");
        assertThat(dto.buildingType()).isEqualTo("GARAGE");
        assertThat(dto.size()).isEqualTo(3);
        assertThat(dto.hp()).isEqualTo(10);
        assertThat(dto.maxHp()).isEqualTo(10);
        assertThat(dto.slotId()).isEqualTo(10L);

        verify(messagingTemplate).convertAndSend(eq("/topic/structures"), argThat((Object payload) -> {
            if (!(payload instanceof Map<?, ?> map)) return false;
            return "CREATED".equals(map.get("action")) && dto.equals(map.get("structure"));
        }));
    }

    @Test
    void deployShouldFailWhenNotAllCellsOwned() {
        List<Pixel> area = buildOwnedArea(10, 10, 3, alice);
        area.get(4).setLastModifiedBy(bob);

        when(structureRepository.existsBySlot(slot)).thenReturn(false);
        when(pixelRepository.findAllInAreaWithLock(10, 12, 10, 12)).thenReturn(area);

        assertThatThrownBy(() -> structureService.deployStructure("alice", 0, 10, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("appartenir");

        verify(structureRepository, never()).save(any());
    }

    @Test
    void deployShouldFailWhenOverlappingExistingStructure() {
        List<Pixel> area = buildOwnedArea(10, 10, 3, alice);
        when(structureRepository.existsBySlot(slot)).thenReturn(false);
        when(pixelRepository.findAllInAreaWithLock(10, 12, 10, 12)).thenReturn(area);
        when(structureRepository.findOverlapping(10, 13, 10, 13)).thenReturn(List.of(new Structure()));

        assertThatThrownBy(() -> structureService.deployStructure("alice", 0, 10, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("occupée");

        verify(structureRepository, never()).save(any());
    }

    @Test
    void deployShouldFailWhenOutOfBoundsOrOnCapitalOrBroken() {
        when(structureRepository.existsBySlot(slot)).thenReturn(false);

        assertThatThrownBy(() -> structureService.deployStructure("alice", 0, 98, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("limites");

        List<Pixel> areaWithCap = buildOwnedArea(10, 10, 3, alice);
        areaWithCap.get(0).setCapital(true);
        when(pixelRepository.findAllInAreaWithLock(10, 12, 10, 12)).thenReturn(areaWithCap);

        assertThatThrownBy(() -> structureService.deployStructure("alice", 0, 10, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Capitale");

        slot.setBroken(true);
        assertThatThrownBy(() -> structureService.deployStructure("alice", 0, 10, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cassé");
    }

    @Test
    void repairSlotShouldDebit50PercentBasePriceAndClearBrokenFlag() {
        slot.setBroken(true);
        when(walletRepository.findByUserUsernameWithLock("alice")).thenReturn(Optional.of(aliceWallet));
        when(walletRepository.decrementMoneys(1L, 500L)).thenReturn(1); // 50% of 1000
        when(slotRepository.findByUserOrderBySlotIndexAsc(alice)).thenReturn(List.of(slot));

        List<Slot> updated = slotService.repairSlot("alice", 0);

        assertThat(slot.isBroken()).isFalse();
        assertThat(updated).hasSize(1);
        verify(walletRepository).decrementMoneys(1L, 500L);
        verify(userStatsService).addMoneySpent(alice, 500L);
        verify(scoreboardService).pushScoreboard();
    }

    @Test
    void placeBuildingShouldFailWhenBrokenOrDeployedOrNonBuildingCategory() {
        UpgradeDefinition workerDef = new UpgradeDefinition();
        workerDef.setCategory("WORKER");
        when(gameConfigService.getUpgrades()).thenReturn(Map.of(
                "GARAGE", garageDef,
                "WORKER", workerDef
        ));

        // 1) Non-BUILDING category
        assertThatThrownBy(() -> slotService.placeBuilding("alice", 0, "WORKER"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("invalide");

        // 2) Broken slot
        slot.setBroken(true);
        assertThatThrownBy(() -> slotService.placeBuilding("alice", 0, "GARAGE"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cassé");

        // 3) Deployed slot on r/place
        slot.setBroken(false);
        when(structureRepository.existsBySlot(slot)).thenReturn(true);
        assertThatThrownBy(() -> slotService.placeBuilding("alice", 0, "GARAGE"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("déployé");
    }

    @Test
    void destroyBuildingShouldRejectBrokenSlotAndBroadcastDestroyedWhenHealthyAndDeployed() {
        slot.setBroken(true);
        assertThatThrownBy(() -> slotService.destroyBuilding("alice", 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cassé");

        slot.setBroken(false);
        Structure deployed = new Structure();
        deployed.setId(88L);
        deployed.setSlot(slot);
        deployed.setOwner(alice);
        when(structureRepository.findBySlot(slot)).thenReturn(Optional.of(deployed));
        when(slotRepository.findByUserOrderBySlotIndexAsc(alice)).thenReturn(List.of(slot));

        slotService.destroyBuilding("alice", 0);

        assertThat(slot.getBuildingType()).isNull();
        verify(structureRepository).delete(deployed);
        verify(messagingTemplate).convertAndSend(eq("/topic/structures"), argThat((Object payload) ->
                payload instanceof Map<?, ?> m
                        && "DESTROYED".equals(m.get("action"))
                        && Long.valueOf(88L).equals(m.get("structureId"))));
    }
}
