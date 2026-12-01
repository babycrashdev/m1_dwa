// Généré à l'aide de l'IA (titouan)
/* Je suis repansser dessus pour le faire fonctionner, sans l'aide des IA trop bête (Damien) */
package com.example.m1dwa.service;

import com.example.m1dwa.dto.ScoreboardEntryDTO;
import com.example.m1dwa.model.Slot;
import com.example.m1dwa.model.Upgrade;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.*;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ScoreboardService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final UpgradeRepository upgradeRepository;
    private final SlotRepository slotRepository;
    private final PixelRepository pixelRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ClickerService clickerService;

    public ScoreboardService(
            UserRepository userRepository,
            WalletRepository walletRepository,
            UpgradeRepository upgradeRepository,
            SlotRepository slotRepository,
            PixelRepository pixelRepository,
            SimpMessagingTemplate messagingTemplate,
            @Lazy ClickerService clickerService) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.upgradeRepository = upgradeRepository;
        this.slotRepository = slotRepository;
        this.pixelRepository = pixelRepository;
        this.messagingTemplate = messagingTemplate;
        this.clickerService = clickerService;
    }

    @Transactional(readOnly = true)
    public void pushScoreboard() {
        List<ScoreboardEntryDTO> entries = getScoreboardEntries();

        messagingTemplate.convertAndSend("/topic/scoreboard", Map.of(
            "type", "full",
            "entries", entries
        ));
    }

    @Transactional(readOnly = true)
    public List<ScoreboardEntryDTO> getScoreboardEntries() {
        List<User> users = userRepository.findAll();

        Map<Long, Wallet> walletsByUserId = walletRepository.findAll().stream()
                .filter(w -> w.getUser() != null && w.getUser().getId() != null)
                .collect(Collectors.toMap(w -> w.getUser().getId(), w -> w, (a, b) -> a));

        Map<Long, List<Upgrade>> upgradesByUserId = upgradeRepository.findAll().stream()
                .filter(u -> u.getUser() != null && u.getUser().getId() != null)
                .collect(Collectors.groupingBy(u -> u.getUser().getId()));

        Map<Long, List<Slot>> slotsByUserId = slotRepository.findAll().stream()
                .filter(s -> s.getUser() != null && s.getUser().getId() != null)
                .collect(Collectors.groupingBy(s -> s.getUser().getId()));

        Map<Long, Long> pixelCountByUserId = new HashMap<>();
        Map<Long, LocalDateTime> oldestPixelByUserId = new HashMap<>();
        for (Object[] row : pixelRepository.findPixelStatsByUser()) {
            Long userId = ((Number) row[0]).longValue();
            long count = ((Number) row[1]).longValue();
            LocalDateTime oldest = (LocalDateTime) row[2];
            pixelCountByUserId.put(userId, count);
            if (oldest != null) {
                oldestPixelByUserId.put(userId, oldest);
            }
        }

        LocalDateTime now = LocalDateTime.now();

        return users.stream().map(user -> {
            Long userId = user.getId();
            Wallet wallet = walletsByUserId.get(userId);
            long moneys = (wallet != null) ? wallet.getMoneys() : 0L;
            long historicalRecord = (wallet != null) ? wallet.getPixelRecordSeconds() : 0L;

            List<Upgrade> upgrades = upgradesByUserId.getOrDefault(userId, Collections.emptyList());
            List<Slot> slots = slotsByUserId.getOrDefault(userId, Collections.emptyList());

            int totalUpgradeLevels = upgrades.stream()
                .mapToInt(u -> u.getLevel() + u.getEfficiencyLevel() + u.getProductionLevel())
                .sum();
            int unlockedSlots = (int) slots.stream()
                .filter(Slot::isUnlocked)
                .count();
            long totalPixels = pixelCountByUserId.getOrDefault(userId, 0L);

            LocalDateTime oldestDate = oldestPixelByUserId.get(userId);
            long pixelRecord = historicalRecord;
            if (oldestDate != null) {
                long currentSurvival = Duration.between(oldestDate, now).getSeconds();
                pixelRecord = Math.max(historicalRecord, currentSurvival);
            }

            double passiveIncome = clickerService.calculatePassiveIncome(upgrades);
            long clickBonus = clickerService.calculateTotalClickValue(upgrades, slots);

            return new ScoreboardEntryDTO(
                user.getUsername(),
                user.getCountry(),
                moneys,
                totalUpgradeLevels,
                unlockedSlots,
                totalPixels,
                pixelRecord,
                passiveIncome,
                clickBonus
            );
        }).collect(Collectors.toList());
    }

    public long getRecord(User user, long historicalRecord) {
        return pixelRepository.findOldestPixelDateByUser(user)
            .map(oldestDate -> {
                long currentSurvival = Duration.between(oldestDate, LocalDateTime.now()).getSeconds();
                return Math.max(historicalRecord, currentSurvival);
            })
            .orElse(historicalRecord);
    }
}
