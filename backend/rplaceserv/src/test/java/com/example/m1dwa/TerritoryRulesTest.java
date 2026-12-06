package com.example.m1dwa;

import com.example.m1dwa.config.RPlaceConfig;
import com.example.m1dwa.dto.PixelDTO;
import com.example.m1dwa.dto.PlacePixelRequest;
import com.example.m1dwa.model.Biome;
import com.example.m1dwa.model.Brush;
import com.example.m1dwa.model.Pixel;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.BrushRepository;
import com.example.m1dwa.repository.ColorRepository;
import com.example.m1dwa.repository.PixelRepository;
import com.example.m1dwa.repository.StructureRepository;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.WalletRepository;
import com.example.m1dwa.service.GameConfigService;
import com.example.m1dwa.service.PixelService;
import com.example.m1dwa.service.ScoreboardService;
import com.example.m1dwa.service.UserStatsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TerritoryRulesTest {

    @Mock private PixelRepository pixelRepository;
    @Mock private UserRepository userRepository;
    @Mock private WalletRepository walletRepository;
    @Mock private ColorRepository colorRepository;
    @Mock private BrushRepository brushRepository;
    @Mock private StructureRepository structureRepository;
    @Mock private GameConfigService gameConfigService;
    @Mock private ScoreboardService scoreboardService;
    @Mock private UserStatsService userStatsService;

    @InjectMocks
    private PixelService pixelService;

    private User alice;
    private User bob;
    private Wallet aliceWallet;
    private RPlaceConfig rplaceConfig;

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

        rplaceConfig = new RPlaceConfig();
        rplaceConfig.setGridSize(100);
        rplaceConfig.setInitialPrice(10L);
        rplaceConfig.setPixelPriceIncrement(5L);
        rplaceConfig.setBiomeSeed(42L);

        lenient().when(gameConfigService.getRplaceConfig()).thenReturn(rplaceConfig);
        lenient().when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        lenient().when(walletRepository.findByUserUsernameWithLock("alice")).thenReturn(Optional.of(aliceWallet));
    }

    @Test
    void capitalPlacementShouldSucceedOutsideRadius10AndExposeFieldsInDtoJson() throws Exception {
        Pixel existingCap = new Pixel(20, 20, "#000000", Biome.PLAINE);
        existingCap.setCapital(true);
        existingCap.setLastModifiedBy(bob);

        Pixel target = new Pixel(31, 20, "#FFFFFF", Biome.FORET); // distance Chebyshev = 11

        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(false);
        when(pixelRepository.findByIsCapitalTrue()).thenReturn(List.of(existingCap));
        when(pixelRepository.findAllInAreaWithLock(31, 31, 20, 20)).thenReturn(List.of(target));
        when(walletRepository.decrementMoneys(1L, 10L)).thenReturn(1);

        PixelDTO dto = pixelService.placePixel(new PlacePixelRequest(31, 20, "#FF4500"), "alice");

        assertThat(dto.isCapital()).isTrue();
        assertThat(dto.biome()).isEqualTo(Biome.FORET);
        assertThat(target.isCapital()).isTrue();

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        String json = mapper.writeValueAsString(dto);
        assertThat(json).contains("\"biome\":\"FORET\"");
        assertThat(json).contains("\"isCapital\":true");
    }

    @Test
    void capitalPlacementShouldBeRejectedWithinChebyshevRadius10() {
        Pixel existingCap = new Pixel(20, 20, "#000000", Biome.PLAINE);
        existingCap.setCapital(true);
        existingCap.setLastModifiedBy(bob);

        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(false);
        when(pixelRepository.findByIsCapitalTrue()).thenReturn(List.of(existingCap));

        assertThatThrownBy(() -> pixelService.placePixel(new PlacePixelRequest(30, 25, "#FF4500"), "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("10 blocs");

        verify(pixelRepository, never()).findAllInAreaWithLock(anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    void capitalPlacementShouldRejectBrushLargerThan1x1() {
        when(brushRepository.findByUserUsername("alice")).thenReturn(List.of(new Brush(alice, "3x3")));
        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(false);

        List<PlacePixelRequest> brushReq = List.of(
                new PlacePixelRequest(10, 10, "#FF4500"),
                new PlacePixelRequest(11, 10, "#FF4500")
        );

        assertThatThrownBy(() -> pixelService.placePixels(brushReq, "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Capitale");
    }

    @Test
    void expansionShouldRejectNonContiguousOrDiagonalOnlyPixel() {
        Pixel owned = new Pixel(50, 50, "#FF4500", Biome.PLAINE);
        owned.setLastModifiedBy(alice);
        owned.setCapital(true);

        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(true);
        // Diagonal (51, 51) queries owned in [50..52, 50..52] — owned is only at (50, 50)
        when(pixelRepository.findOwnedInArea(alice, 50, 52, 50, 52)).thenReturn(List.of(owned));

        assertThatThrownBy(() -> pixelService.placePixel(new PlacePixelRequest(51, 51, "#FF4500"), "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("à côté de votre territoire");

        verify(walletRepository, never()).decrementMoneys(anyLong(), anyLong());
    }

    @Test
    void expansionWithBrushShouldSucceedWhenAtLeastOnePixelTouchesTerritory() {
        Pixel owned = new Pixel(10, 10, "#FF4500", Biome.PLAINE);
        owned.setLastModifiedBy(alice);
        owned.setCapital(true);

        when(brushRepository.findByUserUsername("alice")).thenReturn(List.of(new Brush(alice, "3x3")));
        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(true);
        // Request covers x=[11..12], y=[9..10]; expanded search is x=[10..13], y=[8..11]
        when(pixelRepository.findOwnedInArea(alice, 10, 13, 8, 11)).thenReturn(List.of(owned));
        when(pixelRepository.findAllInAreaWithLock(11, 12, 9, 10)).thenReturn(List.of(
                new Pixel(11, 9, "#FFFFFF", Biome.PLAINE),
                new Pixel(12, 9, "#FFFFFF", Biome.PLAINE),
                new Pixel(11, 10, "#FFFFFF", Biome.PLAINE),
                new Pixel(12, 10, "#FFFFFF", Biome.PLAINE)
        ));
        when(walletRepository.decrementMoneys(1L, 40L)).thenReturn(1);

        List<PlacePixelRequest> req = List.of(
                new PlacePixelRequest(11, 9, "#FF4500"),
                new PlacePixelRequest(12, 9, "#FF4500"),
                new PlacePixelRequest(11, 10, "#FF4500"),
                new PlacePixelRequest(12, 10, "#FF4500")
        );

        List<PixelDTO> result = pixelService.placePixels(req, "alice");
        assertThat(result).hasSize(4);
        verify(walletRepository).decrementMoneys(1L, 40L);
    }

    @Test
    void expansionShouldRefuseOverwritingEnemyCapital() {
        Pixel aliceCap = new Pixel(20, 20, "#FF4500", Biome.PLAINE);
        aliceCap.setLastModifiedBy(alice);
        aliceCap.setCapital(true);

        Pixel bobCap = new Pixel(21, 20, "#3690EA", Biome.PLAINE);
        bobCap.setLastModifiedBy(bob);
        bobCap.setCapital(true);

        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(true);
        when(pixelRepository.findOwnedInArea(alice, 20, 22, 19, 21)).thenReturn(List.of(aliceCap));
        when(pixelRepository.findAllInAreaWithLock(21, 21, 20, 20)).thenReturn(List.of(bobCap));

        assertThatThrownBy(() -> pixelService.placePixel(new PlacePixelRequest(21, 20, "#FF4500"), "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Capitale ennemie");

        verify(walletRepository, never()).decrementMoneys(anyLong(), anyLong());
    }

    @Test
    void expansionShouldApplyMontagne2xAndMer3xBiomeMultipliersToWallet() {
        Pixel owned = new Pixel(30, 30, "#FF4500", Biome.PLAINE);
        owned.setLastModifiedBy(alice);
        owned.setCapital(true);

        Pixel mountainPixel = new Pixel(31, 30, "#FFFFFF", Biome.MONTAGNE);
        mountainPixel.setPrice(10L);

        Pixel seaPixel = new Pixel(30, 31, "#FFFFFF", Biome.MER);
        seaPixel.setPrice(10L);

        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(true);
        when(pixelRepository.findOwnedInArea(alice, 30, 32, 29, 31)).thenReturn(List.of(owned));
        when(pixelRepository.findAllInAreaWithLock(31, 31, 30, 30)).thenReturn(List.of(mountainPixel));
        when(walletRepository.decrementMoneys(1L, 20L)).thenReturn(1);

        PixelDTO mountainDto = pixelService.placePixel(new PlacePixelRequest(31, 30, "#FF4500"), "alice");
        assertThat(mountainDto.biome()).isEqualTo(Biome.MONTAGNE);
        assertThat(mountainDto.price()).isEqualTo(15L); // base price 10 + 5 increment
        verify(walletRepository).decrementMoneys(eq(1L), eq(20L)); // 10 * 2

        when(pixelRepository.findOwnedInArea(alice, 29, 31, 30, 32)).thenReturn(List.of(owned));
        when(pixelRepository.findAllInAreaWithLock(30, 30, 31, 31)).thenReturn(List.of(seaPixel));
        when(walletRepository.decrementMoneys(1L, 30L)).thenReturn(1);

        PixelDTO seaDto = pixelService.placePixel(new PlacePixelRequest(30, 31, "#FF4500"), "alice");
        assertThat(seaDto.biome()).isEqualTo(Biome.MER);
        assertThat(seaDto.price()).isEqualTo(15L);
        verify(walletRepository).decrementMoneys(eq(1L), eq(30L)); // 10 * 3
    }

    @Test
    void brushShouldBeRejectedAtomicallyWhenBalanceInsufficientForFullBrush() {
        aliceWallet.setMoneys(10L); // Enough for 1 pixel only

        Pixel owned = new Pixel(10, 10, "#FF4500", Biome.PLAINE);
        owned.setLastModifiedBy(alice);
        owned.setCapital(true);

        Pixel nonAdjacent = new Pixel(12, 10, "#FFFFFF", Biome.PLAINE);
        nonAdjacent.setPrice(10L);
        Pixel adjacent = new Pixel(11, 10, "#FFFFFF", Biome.PLAINE);
        adjacent.setPrice(10L);

        when(brushRepository.findByUserUsername("alice")).thenReturn(List.of(new Brush(alice, "3x3")));
        when(pixelRepository.existsByLastModifiedByAndIsCapitalTrue(alice)).thenReturn(true);
        when(pixelRepository.findOwnedInArea(alice, 10, 13, 9, 11)).thenReturn(List.of(owned));
        when(pixelRepository.findAllInAreaWithLock(11, 12, 10, 10)).thenReturn(List.of(nonAdjacent, adjacent));

        List<PlacePixelRequest> req = List.of(
                new PlacePixelRequest(12, 10, "#FF4500"),
                new PlacePixelRequest(11, 10, "#FF4500")
        );

        assertThatThrownBy(() -> pixelService.placePixels(req, "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Solde insuffisant");

        verify(pixelRepository, never()).saveAllAndFlush(anyList());
        verify(walletRepository, never()).decrementMoneys(anyLong(), anyLong());
    }
}
