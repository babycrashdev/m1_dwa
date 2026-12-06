package com.example.m1dwa;

import com.example.m1dwa.config.RPlaceConfig;
import com.example.m1dwa.dto.PixelDTO;
import com.example.m1dwa.dto.PlacePixelRequest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PixelSecurityTest {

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
        aliceWallet.setMoneys(1000L);

        rplaceConfig = new RPlaceConfig();
        rplaceConfig.setGridSize(100);
        rplaceConfig.setInitialPrice(10L);
        rplaceConfig.setPixelPriceIncrement(5L);

        lenient().when(gameConfigService.getRplaceConfig()).thenReturn(rplaceConfig);
        lenient().when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        lenient().when(walletRepository.findByUserUsernameWithLock("alice")).thenReturn(Optional.of(aliceWallet));
    }

    @Test
    void shouldRejectInvalidHexColor() {
        assertThatThrownBy(() -> pixelService.placePixel(new PlacePixelRequest(5, 5, "red"), "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("hexadécimal");
        verify(pixelRepository, never()).findAllInAreaWithLock(anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    void shouldRejectUnownedPastelColor() {
        when(colorRepository.existsByUserAndColorCode(alice, "#FFB7CE")).thenReturn(false);

        assertThatThrownBy(() -> pixelService.placePixel(new PlacePixelRequest(5, 5, "#ffb7ce"), "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("non possédée");
        verify(walletRepository, never()).decrementMoneys(anyLong(), anyLong());
    }

    @Test
    void shouldAcceptOwnedPastelColorAndDecrementAtomicallyAfterFlush() {
        when(colorRepository.existsByUserAndColorCode(alice, "#FFB7CE")).thenReturn(true);
        when(pixelRepository.findAllInAreaWithLock(5, 5, 5, 5))
                .thenReturn(List.of(new Pixel(5, 5, "#FFFFFF")));
        when(walletRepository.decrementMoneys(1L, 10L)).thenReturn(1);

        PixelDTO dto = pixelService.placePixel(new PlacePixelRequest(5, 5, "#ffb7ce"), "alice");

        assertThat(dto).isNotNull();
        assertThat(dto.color()).isEqualTo("#FFB7CE");
        assertThat(dto.price()).isEqualTo(15L);

        InOrder inOrder = inOrder(pixelRepository, walletRepository);
        inOrder.verify(pixelRepository).saveAllAndFlush(anyList());
        inOrder.verify(walletRepository).decrementMoneys(1L, 10L);
    }

    @Test
    void shouldRejectMultiPixelWhenBrushNotOwned() {
        when(brushRepository.findByUserUsername("alice")).thenReturn(List.of());

        List<PlacePixelRequest> brushReq = List.of(
                new PlacePixelRequest(10, 10, "#FF4500"),
                new PlacePixelRequest(11, 10, "#FF4500")
        );

        assertThatThrownBy(() -> pixelService.placePixels(brushReq, "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Pinceau");
        verify(pixelRepository, never()).findAllInAreaWithLock(anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    void shouldRejectSquare3x3WhenOnlyCircleC3x3IsOwned() {
        when(brushRepository.findByUserUsername("alice")).thenReturn(List.of(new Brush(alice, "C3x3")));

        List<PlacePixelRequest> square3x3 = List.of(
                new PlacePixelRequest(0, 0, "#FF4500"), new PlacePixelRequest(1, 0, "#FF4500"), new PlacePixelRequest(2, 0, "#FF4500"),
                new PlacePixelRequest(0, 1, "#FF4500"), new PlacePixelRequest(1, 1, "#FF4500"), new PlacePixelRequest(2, 1, "#FF4500"),
                new PlacePixelRequest(0, 2, "#FF4500"), new PlacePixelRequest(1, 2, "#FF4500"), new PlacePixelRequest(2, 2, "#FF4500")
        );

        assertThatThrownBy(() -> pixelService.placePixels(square3x3, "alice"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Pinceau");
    }

    @Test
    void shouldRejectFullGridDosLockAttemptEvenWithLargestBrush() {
        when(brushRepository.findByUserUsername("alice")).thenReturn(List.of(new Brush(alice, "9x9")));

        List<PlacePixelRequest> dosRequest = List.of(
                new PlacePixelRequest(0, 0, "#FF4500"),
                new PlacePixelRequest(99, 99, "#FF4500")
        );

        assertThatThrownBy(() -> pixelService.placePixels(dosRequest, "alice"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(pixelRepository, never()).findAllInAreaWithLock(anyInt(), anyInt(), anyInt(), anyInt());
    }

    @Test
    void shouldFailWhenAtomicWalletDecrementReturnsZero() {
        when(pixelRepository.findAllInAreaWithLock(2, 2, 2, 2))
                .thenReturn(List.of(new Pixel(2, 2, "#FFFFFF")));
        when(walletRepository.decrementMoneys(1L, 10L)).thenReturn(0);

        assertThatThrownBy(() -> pixelService.placePixel(new PlacePixelRequest(2, 2, "#FF4500"), "alice"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Solde insuffisant");
    }

    @Test
    void shouldNotIncrementTimesOverwrittenWhenUserOverwritesOwnPixel() {
        Pixel ownPixel = new Pixel(3, 3, "#000000");
        ownPixel.setLastModifiedBy(alice);
        ownPixel.setLastModifiedAt(LocalDateTime.now().minusSeconds(30));
        ownPixel.setPrice(15L);

        when(pixelRepository.findAllInAreaWithLock(3, 3, 3, 3)).thenReturn(List.of(ownPixel));
        when(walletRepository.decrementMoneys(1L, 15L)).thenReturn(1);

        pixelService.placePixel(new PlacePixelRequest(3, 3, "#FF4500"), "alice");

        verify(userStatsService, never()).addTimesOverwritten(any(), anyInt());
    }

    @Test
    void shouldIncrementTimesOverwrittenWhenOverwritingAnotherUser() {
        Pixel bobsPixel = new Pixel(4, 4, "#000000");
        bobsPixel.setLastModifiedBy(bob);
        bobsPixel.setLastModifiedAt(LocalDateTime.now().minusSeconds(30));
        bobsPixel.setPrice(15L);

        when(pixelRepository.findAllInAreaWithLock(4, 4, 4, 4)).thenReturn(List.of(bobsPixel));
        when(walletRepository.decrementMoneys(1L, 15L)).thenReturn(1);

        pixelService.placePixel(new PlacePixelRequest(4, 4, "#FF4500"), "alice");

        verify(userStatsService).addTimesOverwritten(bob, 1);
    }
}
