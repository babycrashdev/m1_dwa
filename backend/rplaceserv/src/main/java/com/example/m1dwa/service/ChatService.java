package com.example.m1dwa.service;

import com.example.m1dwa.dto.ChatErrorDTO;
import com.example.m1dwa.dto.ChatMessageDTO;
import com.example.m1dwa.dto.ChatMessageRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class ChatService {

    public static final int MAX_MESSAGE_LENGTH = 200;
    public static final int MAX_RAW_MESSAGE_LENGTH = 512;
    public static final Duration COOLDOWN = Duration.ofSeconds(1);
    public static final Duration CLEANUP_INTERVAL = Duration.ofMinutes(5);

    public static final String ERROR_EMPTY_MESSAGE = "EMPTY_MESSAGE";
    public static final String ERROR_MESSAGE_TOO_LONG = "MESSAGE_TOO_LONG";
    public static final String ERROR_COOLDOWN_ACTIVE = "COOLDOWN_ACTIVE";

    private final Clock clock;
    private final ConcurrentHashMap<String, Instant> lastMessageAtByUser = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> lastCleanupAt;

    @Autowired
    public ChatService() {
        this(Clock.systemUTC());
    }

    public ChatService(Clock clock) {
        this.clock = clock;
        this.lastCleanupAt = new AtomicReference<>(clock.instant());
    }

    public record ChatProcessResult(ChatMessageDTO message, ChatErrorDTO error) {
        public boolean isSuccess() {
            return message != null;
        }
    }

    public ChatProcessResult processMessage(String username, ChatMessageRequest request) {
        Instant now = clock.instant();
        maybeCleanupExpiredCooldowns(now);

        if (request == null || request.content() == null) {
            return error(ERROR_EMPTY_MESSAGE, "Le message ne peut pas être vide.", now);
        }

        if (request.content().length() > MAX_RAW_MESSAGE_LENGTH) {
            return error(ERROR_MESSAGE_TOO_LONG,
                    "Le message dépasse la limite de " + MAX_MESSAGE_LENGTH + " caractères.", now);
        }

        String normalized = normalizeContent(request.content());
        if (normalized.isEmpty()) {
            return error(ERROR_EMPTY_MESSAGE, "Le message ne peut pas être vide.", now);
        }

        if (normalized.length() > MAX_MESSAGE_LENGTH) {
            return error(ERROR_MESSAGE_TOO_LONG,
                    "Le message dépasse la limite de " + MAX_MESSAGE_LENGTH + " caractères.", now);
        }

        AtomicBoolean allowed = new AtomicBoolean(false);
        lastMessageAtByUser.compute(username, (user, lastSent) -> {
            if (lastSent != null && Duration.between(lastSent, now).compareTo(COOLDOWN) < 0) {
                return lastSent;
            }
            allowed.set(true);
            return now;
        });

        if (!allowed.get()) {
            return error(ERROR_COOLDOWN_ACTIVE, "Merci d'attendre 1 seconde entre chaque message.", now);
        }

        return new ChatProcessResult(new ChatMessageDTO(username, normalized, now), null);
    }

    public int getTrackedUsersCount() {
        return lastMessageAtByUser.size();
    }

    private void maybeCleanupExpiredCooldowns(Instant now) {
        Instant previous = lastCleanupAt.get();
        if (Duration.between(previous, now).compareTo(CLEANUP_INTERVAL) >= 0
                && lastCleanupAt.compareAndSet(previous, now)) {
            lastMessageAtByUser.entrySet().removeIf(
                    entry -> Duration.between(entry.getValue(), now).compareTo(COOLDOWN) >= 0
            );
        }
    }

    private String normalizeContent(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\r' || c == '\n' || c == '\t') {
                sb.append(' ');
            } else if (c >= 0x20 && c != 0x7F) {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }

    private ChatProcessResult error(String code, String message, Instant now) {
        return new ChatProcessResult(null, new ChatErrorDTO(code, message, now));
    }
}
