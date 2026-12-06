package com.example.m1dwa;

import com.example.m1dwa.dto.ChatMessageRequest;
import com.example.m1dwa.service.ChatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class ChatServiceTest {

    private MutableClock clock;
    private ChatService chatService;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-04T16:00:00Z"));
        chatService = new ChatService(clock);
    }

    @Test
    void validMessageShouldBeAcceptedWithTimestampAndUsername() {
        ChatService.ChatProcessResult result = chatService.processMessage(
                "alice", new ChatMessageRequest("  Salut tout le monde !  ")
        );

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.error()).isNull();
        assertThat(result.message().username()).isEqualTo("alice");
        assertThat(result.message().content()).isEqualTo("Salut tout le monde !");
        assertThat(result.message().timestamp()).isEqualTo(clock.instant());
    }

    @Test
    void emptyOrWhitespaceMessageShouldBeRejectedWithoutConsumingCooldown() {
        ChatService.ChatProcessResult nullReq = chatService.processMessage("alice", null);
        ChatService.ChatProcessResult emptyMsg = chatService.processMessage("alice", new ChatMessageRequest(""));
        ChatService.ChatProcessResult spacesMsg = chatService.processMessage("alice", new ChatMessageRequest("   \t\r\n  "));

        assertThat(nullReq.isSuccess()).isFalse();
        assertThat(nullReq.error().code()).isEqualTo(ChatService.ERROR_EMPTY_MESSAGE);
        assertThat(emptyMsg.isSuccess()).isFalse();
        assertThat(emptyMsg.error().code()).isEqualTo(ChatService.ERROR_EMPTY_MESSAGE);
        assertThat(spacesMsg.isSuccess()).isFalse();
        assertThat(spacesMsg.error().code()).isEqualTo(ChatService.ERROR_EMPTY_MESSAGE);

        // Cooldown must not have been consumed by invalid attempts
        ChatService.ChatProcessResult validFollowUp = chatService.processMessage("alice", new ChatMessageRequest("Bonjour"));
        assertThat(validFollowUp.isSuccess()).isTrue();
    }

    @Test
    void messageWithExactly200CharsShouldBeAccepted() {
        String exactly200 = "a".repeat(200);

        ChatService.ChatProcessResult result = chatService.processMessage("alice", new ChatMessageRequest(exactly200));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.message().content()).hasSize(200);
    }

    @Test
    void messageWith201CharsShouldBeRejectedWithoutConsumingCooldown() {
        String tooLong201 = "a".repeat(201);

        ChatService.ChatProcessResult rejected = chatService.processMessage("alice", new ChatMessageRequest(tooLong201));

        assertThat(rejected.isSuccess()).isFalse();
        assertThat(rejected.error().code()).isEqualTo(ChatService.ERROR_MESSAGE_TOO_LONG);
        assertThat(rejected.error().message()).contains("200");

        // Cooldown must not have been consumed
        ChatService.ChatProcessResult validFollowUp = chatService.processMessage("alice", new ChatMessageRequest("Court"));
        assertThat(validFollowUp.isSuccess()).isTrue();
    }

    @Test
    void messageSentWithinCooldownShouldBeRejectedAndAllowedAfterOneSecond() {
        ChatService.ChatProcessResult first = chatService.processMessage("alice", new ChatMessageRequest("Message 1"));
        assertThat(first.isSuccess()).isTrue();

        clock.advance(Duration.ofMillis(400));
        ChatService.ChatProcessResult tooFast = chatService.processMessage("alice", new ChatMessageRequest("Message 2"));
        assertThat(tooFast.isSuccess()).isFalse();
        assertThat(tooFast.error().code()).isEqualTo(ChatService.ERROR_COOLDOWN_ACTIVE);

        clock.advance(Duration.ofMillis(599)); // total 999ms
        ChatService.ChatProcessResult stillTooFast = chatService.processMessage("alice", new ChatMessageRequest("Message 3"));
        assertThat(stillTooFast.isSuccess()).isFalse();
        assertThat(stillTooFast.error().code()).isEqualTo(ChatService.ERROR_COOLDOWN_ACTIVE);

        clock.advance(Duration.ofMillis(1)); // total 1000ms
        ChatService.ChatProcessResult allowedAgain = chatService.processMessage("alice", new ChatMessageRequest("Message 4"));
        assertThat(allowedAgain.isSuccess()).isTrue();
        assertThat(allowedAgain.message().content()).isEqualTo("Message 4");
    }

    @Test
    void cooldownShouldBeIsolatedPerUser() {
        ChatService.ChatProcessResult aliceMsg = chatService.processMessage("alice", new ChatMessageRequest("Hi"));
        ChatService.ChatProcessResult bobMsg = chatService.processMessage("bob", new ChatMessageRequest("Hello"));

        assertThat(aliceMsg.isSuccess()).isTrue();
        assertThat(bobMsg.isSuccess()).isTrue();
    }

    @Test
    void htmlAndScriptPayloadShouldBePreservedAsRawPlainText() {
        String xssPayload = "<img src=x onerror=\"alert(1)\"><script>alert('xss')</script>";

        ChatService.ChatProcessResult result = chatService.processMessage("alice", new ChatMessageRequest(xssPayload));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.message().content()).isEqualTo(xssPayload);
    }

    @Test
    void oversizedRawPayloadShouldBeRejectedBeforeNormalizationWithoutConsumingCooldown() {
        String hugeWhitespacePayload = " ".repeat(ChatService.MAX_RAW_MESSAGE_LENGTH + 1);

        ChatService.ChatProcessResult rejected = chatService.processMessage("alice", new ChatMessageRequest(hugeWhitespacePayload));

        assertThat(rejected.isSuccess()).isFalse();
        assertThat(rejected.error().code()).isEqualTo(ChatService.ERROR_MESSAGE_TOO_LONG);

        ChatService.ChatProcessResult validFollowUp = chatService.processMessage("alice", new ChatMessageRequest("OK"));
        assertThat(validFollowUp.isSuccess()).isTrue();
    }

    @Test
    void expiredCooldownEntriesShouldBeCleanedUpPeriodically() {
        assertThat(chatService.processMessage("alice", new ChatMessageRequest("Msg 1")).isSuccess()).isTrue();
        assertThat(chatService.processMessage("bob", new ChatMessageRequest("Msg 2")).isSuccess()).isTrue();
        assertThat(chatService.getTrackedUsersCount()).isEqualTo(2);

        clock.advance(ChatService.CLEANUP_INTERVAL);

        assertThat(chatService.processMessage("charlie", new ChatMessageRequest("Msg 3")).isSuccess()).isTrue();
        assertThat(chatService.getTrackedUsersCount()).isEqualTo(1);
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration duration) {
            this.current = this.current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
