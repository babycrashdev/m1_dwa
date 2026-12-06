package com.example.m1dwa.service;

import com.example.m1dwa.dto.PixelDTO;
import com.example.m1dwa.dto.PlacePixelRequest;
import com.example.m1dwa.model.Biome;
import com.example.m1dwa.model.Brush;
import com.example.m1dwa.model.Pixel;
import com.example.m1dwa.model.Structure;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.BrushRepository;
import com.example.m1dwa.repository.ColorRepository;
import com.example.m1dwa.repository.PixelRepository;
import com.example.m1dwa.repository.StructureRepository;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class PixelService {

    private static final int MAX_PIXELS_PER_REQUEST = 81;
    private static final Pattern HEX_COLOR_PATTERN = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Set<String> FREE_COLORS = Set.of(
            "#FF4500", "#FFA800", "#FFD635", "#00A368",
            "#3690EA", "#FFFFFF", "#811E9F", "#000000"
    );
    private static final Set<String> PAID_COLORS = Set.of(
            "#FFB7CE", "#AEC6CF", "#B2F2BB"
    );

    private final PixelRepository pixelRepository;
    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final ColorRepository colorRepository;
    private final BrushRepository brushRepository;
    private final StructureRepository structureRepository;
    private final GameConfigService gameConfigService;
    private final ScoreboardService scoreboardService;
    private final UserStatsService userStatsService;

    @Transactional
    public PixelDTO placePixel(PlacePixelRequest request, String username) {
        if (request == null) {
            throw new IllegalArgumentException("Requête de pixel invalide");
        }
        return placePixels(List.of(request), username).stream().findFirst().orElse(null);
    }

    @Transactional
    /* Utilisation de l'IA lors de debbugage */
    public List<PixelDTO> placePixels(List<PlacePixelRequest> requests, String username) {
        if (requests == null || requests.isEmpty()) {
            throw new IllegalArgumentException("Aucun pixel fourni");
        }
        if (requests.size() > MAX_PIXELS_PER_REQUEST) {
            throw new IllegalArgumentException("Nombre de pixels par requête dépassé (max " + MAX_PIXELS_PER_REQUEST + ")");
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé: " + username));

        int gridSize = gameConfigService.getRplaceConfig().getGridSize();
        long initialPrice = gameConfigService.getRplaceConfig().getInitialPrice();
        long priceIncrement = gameConfigService.getRplaceConfig().getPixelPriceIncrement();

        int maxBrushDim = 1;
        List<Brush> ownedBrushes = Collections.emptyList();
        if (requests.size() > 1) {
            ownedBrushes = brushRepository.findByUserUsername(username);
            maxBrushDim = resolveMaxBrushDimension(ownedBrushes);
            if (maxBrushDim <= 1 || requests.size() > maxBrushDim * maxBrushDim) {
                throw new IllegalArgumentException("Pinceau non possédé ou taille excessive");
            }
        }

        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        Set<String> validatedColors = new HashSet<>();
        Set<String> seenCoordinates = new HashSet<>();

        for (PlacePixelRequest r : requests) {
            if (r == null) {
                throw new IllegalArgumentException("Pixel nul dans la requête");
            }
            if (r.x() < 0 || r.x() >= gridSize || r.y() < 0 || r.y() >= gridSize) {
                throw new IllegalArgumentException("Coordonnées hors de la grille: (" + r.x() + ", " + r.y() + ")");
            }
            if (!seenCoordinates.add(r.x() + "," + r.y())) {
                throw new IllegalArgumentException("Coordonnée dupliquée dans la requête: (" + r.x() + ", " + r.y() + ")");
            }
            validateColorOwnership(user, r.color(), validatedColors);

            minX = Math.min(minX, r.x());
            maxX = Math.max(maxX, r.x());
            minY = Math.min(minY, r.y());
            maxY = Math.max(maxY, r.y());
        }

        int ySpan = maxY - minY + 1;
        if (ySpan > maxBrushDim) {
            throw new IllegalArgumentException("Zone verticale de placement trop grande");
        }

        int xSpanDirect = maxX - minX + 1;
        int effectiveXSpan = xSpanDirect;
        boolean wrappedHorizontally = false;
        int leftMax = -1;
        int rightMin = gridSize;

        if (xSpanDirect > maxBrushDim) {
            for (PlacePixelRequest r : requests) {
                if (r.x() < maxBrushDim) {
                    leftMax = Math.max(leftMax, r.x());
                } else if (r.x() >= gridSize - maxBrushDim) {
                    rightMin = Math.min(rightMin, r.x());
                } else {
                    throw new IllegalArgumentException("Zone horizontale de placement trop grande");
                }
            }
            int wrappedSpan = (leftMax + 1) + (gridSize - rightMin);
            if (wrappedSpan > maxBrushDim) {
                throw new IllegalArgumentException("Zone horizontale de placement trop grande");
            }
            effectiveXSpan = wrappedSpan;
            wrappedHorizontally = true;
        }

        if (requests.size() > 1 && !canFitOwnedBrush(ownedBrushes, requests.size(), effectiveXSpan, ySpan)) {
            throw new IllegalArgumentException("Pinceau requis non possédé pour cette forme ou taille");
        }

        Wallet wallet = walletRepository.findByUserUsernameWithLock(username)
                .orElseThrow(() -> new RuntimeException("Wallet non trouvé"));

        List<Structure> activeStructures = structureRepository.findAll();
        validateNoStructureOverlap(requests, activeStructures);

        LocalDateTime now = LocalDateTime.now();
        long carrossierCount = activeStructures.stream()
                .filter(s -> s.getOwner() != null && user.getId().equals(s.getOwner().getId())
                        && "CARROSSIER".equalsIgnoreCase(s.getBuildingType()))
                .count();
        long cooldownMs = Math.max(400L, 1000L - carrossierCount * 200L);
        if (user.getLastPixelPlacedAt() != null
                && user.getLastPixelPlacedAt().plusNanos(cooldownMs * 1_000_000L).isAfter(now)) {
            log.warn("Cooldown actif pour l'utilisateur {} ({} ms)", username, cooldownMs);
            return Collections.emptyList();
        }

        boolean hasCapital = pixelRepository.existsByLastModifiedByAndIsCapitalTrue(user);
        if (!hasCapital) {
            if (requests.size() > 1) {
                throw new IllegalArgumentException("Vous devez d'abord poser votre Capitale (1 pixel)");
            }
            PlacePixelRequest target = requests.get(0);
            List<Pixel> capitals = pixelRepository.findByIsCapitalTrue();
            for (Pixel cap : capitals) {
                int chebyshevDist = Math.max(Math.abs(target.x() - cap.getX()), Math.abs(target.y() - cap.getY()));
                if (chebyshevDist <= 10) {
                    throw new IllegalArgumentException("Trop proche d'une Capitale existante (rayon min. 10 blocs)");
                }
            }
        } else {
            verifyFourNeighborContiguity(user, requests, gridSize, minX, maxX, minY, maxY, wrappedHorizontally, leftMax, rightMin);
        }

        List<Pixel> existingPixels;
        if (!wrappedHorizontally) {
            existingPixels = pixelRepository.findAllInAreaWithLock(minX, maxX, minY, maxY);
        } else {
            existingPixels = new ArrayList<>();
            if (leftMax >= 0) {
                existingPixels.addAll(pixelRepository.findAllInAreaWithLock(0, leftMax, minY, maxY));
            }
            if (rightMin < gridSize) {
                existingPixels.addAll(pixelRepository.findAllInAreaWithLock(rightMin, gridSize - 1, minY, maxY));
            }
        }

        activeStructures = structureRepository.findAll();
        validateNoStructureOverlap(requests, activeStructures);

        Map<String, Pixel> pixelMap = new HashMap<>();
        for (Pixel p : existingPixels) {
            pixelMap.put(p.getX() + "," + p.getY(), p);
        }

        List<PixelDTO> placedPixels = new ArrayList<>();
        List<Pixel> pixelsToSave = new ArrayList<>();
        long totalCost = 0;
        long maxPricePlaced = 0;
        long estimatedBalance = wallet.getMoneys();

        for (PlacePixelRequest request : requests) {
            String hexColor = request.color().toUpperCase();
            String key = request.x() + "," + request.y();
            Pixel pixel = pixelMap.getOrDefault(key, new Pixel(request.x(), request.y(), "#FFFFFF"));

            User previousUser = pixel.getLastModifiedBy();
            LocalDateTime lastModified = pixel.getLastModifiedAt();

            if (!hasCapital && pixel.isCapital()) {
                throw new IllegalArgumentException("Impossible d'écraser une Capitale existante");
            }
            if (hasCapital && pixel.isCapital() && previousUser != null && !previousUser.getId().equals(user.getId())) {
                throw new IllegalArgumentException("Impossible d'écraser une Capitale ennemie");
            }

            long basePrice = (pixel.getPrice() > 0) ? pixel.getPrice() : initialPrice;
            Biome biome = pixel.getBiome() != null ? pixel.getBiome() : Biome.PLAINE;
            long effectiveCost = computeEffectivePixelCost(
                    pixel.getX(), pixel.getY(), basePrice, biome, user, previousUser, activeStructures);

            if (estimatedBalance < effectiveCost) {
                log.warn("Solde insuffisant pour {} au pixel ({}, {}): {} < {}", username, request.x(), request.y(),
                        estimatedBalance, effectiveCost);
                throw new IllegalArgumentException("Solde insuffisant (coût : " + effectiveCost + ")");
            }
            if (previousUser != null && lastModified != null && !previousUser.getId().equals(user.getId())) {
                long heldSeconds = Duration.between(lastModified, LocalDateTime.now()).getSeconds();
                if (previousUser.getWallet() != null && heldSeconds > previousUser.getWallet().getPixelRecordSeconds()) {
                    previousUser.getWallet().setPixelRecordSeconds(heldSeconds);
                    walletRepository.save(previousUser.getWallet());
                }
                userStatsService.addTimesOverwritten(previousUser, 1);
            }

            estimatedBalance -= effectiveCost;
            totalCost += effectiveCost;
            if (effectiveCost > maxPricePlaced) maxPricePlaced = effectiveCost;

            pixel.setColor(hexColor);
            pixel.setLastModifiedBy(user);
            pixel.setLastModifiedAt(now);
            pixel.setPrice(basePrice + priceIncrement);
            if (!hasCapital) {
                pixel.setCapital(true);
            }

            pixelsToSave.add(pixel);

            placedPixels.add(new PixelDTO(
                    pixel.getX(),
                    pixel.getY(),
                    pixel.getColor(),
                    pixel.getPrice(),
                    user.getUsername(),
                    pixel.getLastModifiedAt(),
                    pixel.getBiome(),
                    pixel.isCapital()));
        }

        if (placedPixels.isEmpty()) {
            throw new IllegalArgumentException("Solde insuffisant !");
        }

        pixelRepository.saveAllAndFlush(pixelsToSave);

        int updated = walletRepository.decrementMoneys(user.getId(), totalCost);
        if (updated == 0) {
            log.error("Échec de la déduction atomique pour {}: solde insuffisant ou conflit", username);
            throw new RuntimeException("Solde insuffisant ou erreur de transaction");
        }

        userStatsService.addPixelsPlaced(user, placedPixels.size(), totalCost, maxPricePlaced);
        userRepository.updateLastPixelPlacedAt(username, now);
        log.info("{} pixels placés par {} (total déduit: {})", placedPixels.size(), username, totalCost);

        scoreboardService.pushScoreboard();

        return placedPixels;
    }

    private void validateNoStructureOverlap(List<PlacePixelRequest> requests, List<Structure> activeStructures) {
        for (PlacePixelRequest r : requests) {
            for (Structure s : activeStructures) {
                if (r.x() >= s.getX() && r.x() < s.getX() + s.getSize()
                        && r.y() >= s.getY() && r.y() < s.getY() + s.getSize()) {
                    throw new IllegalArgumentException("Impossible d'écraser une case occupée par un bâtiment actif");
                }
            }
        }
    }

    private void verifyFourNeighborContiguity(
            User user,
            List<PlacePixelRequest> requests,
            int gridSize,
            int minX,
            int maxX,
            int minY,
            int maxY,
            boolean wrappedHorizontally,
            int leftMax,
            int rightMin) {
        int qMinY = Math.max(0, minY - 1);
        int qMaxY = Math.min(gridSize - 1, maxY + 1);

        List<Pixel> ownedNeighbors;
        if (!wrappedHorizontally) {
            int qMinX = Math.max(0, minX - 1);
            int qMaxX = Math.min(gridSize - 1, maxX + 1);
            ownedNeighbors = pixelRepository.findOwnedInArea(user, qMinX, qMaxX, qMinY, qMaxY);
        } else {
            ownedNeighbors = new ArrayList<>();
            if (leftMax >= 0) {
                ownedNeighbors.addAll(pixelRepository.findOwnedInArea(
                        user, 0, Math.min(gridSize - 1, leftMax + 1), qMinY, qMaxY));
            }
            if (rightMin < gridSize) {
                ownedNeighbors.addAll(pixelRepository.findOwnedInArea(
                        user, Math.max(0, rightMin - 1), gridSize - 1, qMinY, qMaxY));
            }
        }

        Set<String> ownedCoords = new HashSet<>();
        for (Pixel p : ownedNeighbors) {
            ownedCoords.add(p.getX() + "," + p.getY());
        }

        for (PlacePixelRequest r : requests) {
            int x = r.x();
            int y = r.y();
            if (ownedCoords.contains(x + "," + y)
                    || (x > 0 && ownedCoords.contains((x - 1) + "," + y))
                    || (x + 1 < gridSize && ownedCoords.contains((x + 1) + "," + y))
                    || (y > 0 && ownedCoords.contains(x + "," + (y - 1)))
                    || (y + 1 < gridSize && ownedCoords.contains(x + "," + (y + 1)))) {
                return;
            }
        }

        throw new IllegalArgumentException("Vous ne pouvez poser que sur ou à côté de votre territoire");
    }

    private boolean canFitOwnedBrush(List<Brush> ownedBrushes, int pixelCount, int xSpan, int ySpan) {
        for (Brush brush : ownedBrushes) {
            if (brush == null || brush.getBrushUpgrade() == null) continue;
            String code = brush.getBrushUpgrade().toUpperCase();
            int dim;
            int maxPixels;
            switch (code) {
                case "3X3" -> { dim = 3; maxPixels = 9; }
                case "C3X3" -> { dim = 3; maxPixels = 5; }
                case "5X5" -> { dim = 5; maxPixels = 25; }
                case "C5X5" -> { dim = 5; maxPixels = 21; }
                case "7X7" -> { dim = 7; maxPixels = 49; }
                case "C7X7" -> { dim = 7; maxPixels = 37; }
                case "9X9" -> { dim = 9; maxPixels = 81; }
                case "C9X9" -> { dim = 9; maxPixels = 69; }
                default -> { dim = 1; maxPixels = 1; }
            }
            if (xSpan <= dim && ySpan <= dim && pixelCount <= maxPixels) {
                return true;
            }
        }
        return false;
    }

    private int resolveMaxBrushDimension(List<Brush> ownedBrushes) {
        int maxDim = 1;
        for (Brush brush : ownedBrushes) {
            if (brush == null || brush.getBrushUpgrade() == null) continue;
            String code = brush.getBrushUpgrade().toUpperCase();
            int dim = switch (code) {
                case "3X3", "C3X3" -> 3;
                case "5X5", "C5X5" -> 5;
                case "7X7", "C7X7" -> 7;
                case "9X9", "C9X9" -> 9;
                default -> 1;
            };
            maxDim = Math.max(maxDim, dim);
        }
        return maxDim;
    }

    private void validateColorOwnership(User user, String rawColor, Set<String> validatedColors) {
        if (rawColor == null || !HEX_COLOR_PATTERN.matcher(rawColor).matches()) {
            throw new IllegalArgumentException("Format de couleur hexadécimal invalide");
        }
        String hex = rawColor.toUpperCase();
        if (validatedColors.contains(hex) || FREE_COLORS.contains(hex)) {
            validatedColors.add(hex);
            return;
        }
        if (PAID_COLORS.contains(hex)) {
            if (!colorRepository.existsByUserAndColorCode(user, hex)) {
                throw new IllegalArgumentException("Couleur non possédée: " + hex);
            }
            validatedColors.add(hex);
            return;
        }
        throw new IllegalArgumentException("Couleur non autorisée: " + hex);
    }

    private long computeEffectivePixelCost(
            int px,
            int py,
            long basePrice,
            Biome biome,
            User actor,
            User previousOwner,
            List<Structure> activeStructures) {
        boolean cancelBiomePenalty = false;
        double ownerMultiplier = 1.0;
        double enemyMultiplier = 1.0;

        boolean hasGarageDiscount = false;
        boolean hasAffairesDiscount = false;
        boolean hasConcessionPenalty = false;
        boolean hasExpeditionPenalty = false;

        for (Structure s : activeStructures) {
            if (s.getOwner() == null || s.getOwner().getId() == null || s.getBuildingType() == null) continue;
            int radius = resolveEffectRadius(s.getBuildingType());
            if (radius <= 0) continue;

            int dx = Math.max(0, Math.max(s.getX() - px, px - (s.getX() + s.getSize() - 1)));
            int dy = Math.max(0, Math.max(s.getY() - py, py - (s.getY() + s.getSize() - 1)));
            if (Math.max(dx, dy) > radius) continue;

            String type = s.getBuildingType().toUpperCase();
            boolean isActorOwner = s.getOwner().getId().equals(actor.getId());
            boolean isPreviousOwnerEnemy = previousOwner != null
                    && previousOwner.getId() != null
                    && !previousOwner.getId().equals(actor.getId())
                    && s.getOwner().getId().equals(previousOwner.getId());

            if (isActorOwner) {
                if ("GARAGE".equals(type) && !hasGarageDiscount) {
                    ownerMultiplier *= 0.85;
                    hasGarageDiscount = true;
                } else if ("AFFAIRES".equals(type)) {
                    cancelBiomePenalty = true;
                    if (!hasAffairesDiscount) {
                        ownerMultiplier *= 0.70;
                        hasAffairesDiscount = true;
                    }
                }
            } else if (isPreviousOwnerEnemy) {
                if ("CONCESSION".equals(type) && !hasConcessionPenalty) {
                    enemyMultiplier *= 1.50;
                    hasConcessionPenalty = true;
                } else if ("EXPEDITION".equals(type) && !hasExpeditionPenalty) {
                    enemyMultiplier *= 2.00;
                    hasExpeditionPenalty = true;
                }
            }
        }

        long biomeMultiplier = cancelBiomePenalty ? 1L : biome.getCostMultiplier();
        return Math.max(1L, Math.round(basePrice * biomeMultiplier * ownerMultiplier * enemyMultiplier));
    }

    private int resolveEffectRadius(String buildingType) {
        String key = buildingType.toUpperCase();
        var upgrades = gameConfigService.getUpgrades();
        if (upgrades != null && upgrades.containsKey(key) && upgrades.get(key).getEffectRadius() > 0) {
            return upgrades.get(key).getEffectRadius();
        }
        return switch (key) {
            case "GARAGE" -> 5;
            case "CONCESSION" -> 7;
            case "AFFAIRES" -> 9;
            case "EXPEDITION" -> 10;
            default -> 0;
        };
    }
}
