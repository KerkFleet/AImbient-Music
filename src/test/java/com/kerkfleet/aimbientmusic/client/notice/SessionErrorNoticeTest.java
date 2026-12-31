package com.kerkfleet.aimbientmusic.client.notice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;

/**
 * Once-per-game-session notice posting, prefix, pending title-screen errors,
 * and client-only chat. Fake sink only. No Minecraft chat.
 */
class SessionErrorNoticeTest {

    private static final String SECRET = "sk-distinctive-secret-never-chat";

    @Test
    @DisplayName("Each of the eight error types posts once with a localized key")
    void eightTypesPostOnceEach() {
        SessionErrorHub hub = new SessionErrorHub();
        RecordingSink sink = new RecordingSink();

        hub.markLlmKeyRejected();
        hub.markStabilityKeyRejected();
        hub.markStabilityCreditsExhausted();
        hub.markHostedSignInExpired();
        hub.markHostedCreditsExhausted();
        hub.markHostedUnreachable();
        hub.markSaveFailed();
        hub.markExistingAlert(SessionErrorHub.BYOK_HOURLY_CAP);
        SessionNoticePoster.flush(hub, true, sink);

        assertEquals(
                List.of(
                        SessionErrorHub.LLM_KEY_REJECTED,
                        SessionErrorHub.STABILITY_KEY_REJECTED,
                        SessionErrorHub.STABILITY_CREDITS,
                        SessionErrorHub.HOSTED_SIGN_IN_EXPIRED,
                        SessionErrorHub.HOSTED_CREDITS,
                        SessionErrorHub.HOSTED_UNREACHABLE,
                        SessionErrorHub.SAVE_FAILED,
                        SessionErrorHub.BYOK_HOURLY_CAP),
                sink.keys);
        SessionNoticePoster.flush(hub, true, sink);
        assertEquals(8, sink.keys.size());
    }

    @Test
    @DisplayName("Each error type posts once when triggered separately")
    void eachTypePostsOnceSeparately() {
        assertPostsOnce(SessionErrorHub::markLlmKeyRejected, SessionErrorHub.LLM_KEY_REJECTED);
        assertPostsOnce(SessionErrorHub::markStabilityKeyRejected, SessionErrorHub.STABILITY_KEY_REJECTED);
        assertPostsOnce(SessionErrorHub::markStabilityCreditsExhausted, SessionErrorHub.STABILITY_CREDITS);
        assertPostsOnce(SessionErrorHub::markHostedSignInExpired, SessionErrorHub.HOSTED_SIGN_IN_EXPIRED);
        assertPostsOnce(SessionErrorHub::markHostedCreditsExhausted, SessionErrorHub.HOSTED_CREDITS);
        assertPostsOnce(SessionErrorHub::markLibraryPassEnded, SessionErrorHub.LIBRARY_PASS_ENDED);
        assertPostsOnce(SessionErrorHub::markHostedUnreachable, SessionErrorHub.HOSTED_UNREACHABLE);
        assertPostsOnce(SessionErrorHub::markSaveFailed, SessionErrorHub.SAVE_FAILED);
        assertPostsOnce(hub -> hub.markExistingAlert(SessionErrorHub.BYOK_HOURLY_CAP), SessionErrorHub.BYOK_HOURLY_CAP);
        assertPostsOnce(hub -> hub.markExistingAlert(SessionErrorHub.BYOK_PAUSED), SessionErrorHub.BYOK_PAUSED);
        assertPostsOnce(
                hub -> hub.markExistingAlert(SessionErrorHub.HOSTED_RATE_LIMITED),
                SessionErrorHub.HOSTED_RATE_LIMITED);
        assertPostsOnce(
                hub -> hub.markExistingAlert(SessionErrorHub.HOSTED_SPEND_CAP), SessionErrorHub.HOSTED_SPEND_CAP);
    }

    @Test
    @DisplayName("Repeats, world rejoin, and a second world do not post again")
    void repeatsAndWorldRejoinDoNotPostAgain() {
        SessionErrorHub hub = new SessionErrorHub();
        RecordingSink sink = new RecordingSink();
        hub.markLlmKeyRejected();
        hub.markStabilityKeyRejected();
        hub.markSaveFailed();
        SessionNoticePoster.flush(hub, true, sink);
        hub.markLlmKeyRejected();
        hub.markStabilityKeyRejected();
        hub.markSaveFailed();
        SessionNoticePoster.flush(hub, true, sink);
        SessionNoticePoster.flush(hub, false, sink);
        SessionNoticePoster.flush(hub, true, sink);
        assertEquals(
                List.of(
                        SessionErrorHub.LLM_KEY_REJECTED,
                        SessionErrorHub.STABILITY_KEY_REJECTED,
                        SessionErrorHub.SAVE_FAILED),
                sink.keys);
    }

    @Test
    @DisplayName("A title-screen error stays pending and shows once after entering a world")
    void titleScreenErrorShowsOnceInWorld() {
        SessionErrorHub hub = new SessionErrorHub();
        RecordingSink sink = new RecordingSink();
        hub.markHostedSignInExpired();
        SessionNoticePoster.flush(hub, false, sink);
        assertTrue(sink.keys.isEmpty());
        SessionNoticePoster.flush(hub, true, sink);
        assertEquals(List.of(SessionErrorHub.HOSTED_SIGN_IN_EXPIRED), sink.keys);
        SessionNoticePoster.flush(hub, true, sink);
        assertEquals(1, sink.keys.size());
    }

    @Test
    @DisplayName("Type 5 credits and Library Pass ended share one session slot")
    void hostedCreditsAndLibraryPassShareOneType() {
        SessionErrorHub hub = new SessionErrorHub();
        RecordingSink sink = new RecordingSink();
        hub.markHostedCreditsExhausted();
        hub.markLibraryPassEnded();
        SessionNoticePoster.flush(hub, true, sink);
        assertEquals(List.of(SessionErrorHub.HOSTED_CREDITS), sink.keys);
    }

    @Test
    @DisplayName("Stability auth pause does not also raise the BYOK breaker notice")
    void stabilityAuthDoesNotDoublePostBreaker() {
        SessionErrorHub hub = new SessionErrorHub();
        RecordingSink sink = new RecordingSink();
        hub.markStabilityKeyRejected();
        hub.markExistingAlert(SessionErrorHub.BYOK_PAUSED);
        SessionNoticePoster.flush(hub, true, sink);
        assertEquals(List.of(SessionErrorHub.STABILITY_KEY_REJECTED), sink.keys);
    }

    @Test
    @DisplayName("Chat prefix and lang text match the specified messages and contain no secrets")
    void prefixLangTextAndSecrets() throws Exception {
        String lang = Files.readString(Path.of(
                "src/main/resources/assets/aimbientmusic/lang/en_us.json"));
        assertTrue(lang.contains(
                "Prompt enhancement is off because the OpenAI key was rejected. Music still generates normally."));
        assertTrue(lang.contains(
                "New music generation is off for this session because the Stability key was rejected. "
                        + "Saved tracks still play."));
        assertTrue(lang.contains(
                "New music generation is off for this session because Stability is out of credits or "
                        + "reported a billing error. Check your Stability account. Saved tracks still play."));
        assertTrue(lang.contains(
                "Hosted generation is unavailable because your sign-in expired or is invalid. "
                        + "Sign in again from the AImbient screen. Saved tracks still play."));
        assertTrue(lang.contains("You are out of Hosted credits. Saved tracks and catalog tracks still play."));
        assertTrue(lang.contains("Your Library Pass has ended. Saved tracks and catalog tracks still play."));
        assertTrue(lang.contains(
                "The Hosted service can't be reached. Saved tracks will play until the service is back."));
        assertTrue(lang.contains(
                "AImbient couldn't save a track because the disk is full or the folder isn't writable. "
                        + "Previously saved tracks still play."));
        assertTrue(lang.contains("BYOK generation reached the hourly cap. Saved tracks keep playing."));
        assertTrue(lang.contains("BYOK generation paused after repeated failures. Saved tracks keep playing."));
        assertTrue(lang.contains("Hosted generation is rate limited. Saved tracks keep playing."));
        assertTrue(lang.contains("Hosted generation reached the spend cap. Saved tracks keep playing."));
        assertFalse(lang.contains(SECRET));
        assertEquals("[AImbient] ", SessionErrorHub.CHAT_PREFIX);
        assertEquals(
                "[AImbient] Prompt enhancement is off because the OpenAI key was rejected. "
                        + "Music still generates normally.",
                SessionNoticePoster.prefixed(
                        "Prompt enhancement is off because the OpenAI key was rejected. "
                                + "Music still generates normally."));
        assertFalse(SessionNoticePoster.prefixed("safe").contains(SECRET));
    }

    @Test
    @DisplayName("Chat posting stays client-only and dedicated-server code never loads the sink")
    void chatStaysClientOnly() throws Exception {
        String chat = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/notice/ClientChatNoticeSink.java"));
        String hub = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/domain/models/SessionErrorHub.java"));
        String llm = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/remote/llm/LlmDirector.java"));
        String hosted = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/remote/hosted/HostedGenerationPort.java"));
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));

        assertTrue(chat.contains("@OnlyIn(Dist.CLIENT)"));
        assertTrue(chat.contains("displayClientMessage"));
        assertTrue(chat.contains("SessionErrorHub.CHAT_PREFIX"));
        assertFalse(hub.contains("net.minecraft"));
        assertFalse(hub.contains("displayClientMessage"));
        assertFalse(llm.contains("displayClientMessage"));
        assertFalse(llm.contains("net.minecraft.client"));
        assertFalse(hosted.contains("displayClientMessage"));
        assertFalse(hosted.contains("net.minecraft.client"));
        assertTrue(events.contains("SessionNoticePoster"));
        assertTrue(events.contains("flushSessionNotices"));
        assertFalse(events.contains("BYOK_PAUSE_NOTICE.reset()"));
        assertFalse(events.contains("HOSTED_LIMIT_NOTICE.reset()"));
    }

    private static void assertPostsOnce(Consumer<SessionErrorHub> raise, String key) {
        SessionErrorHub hub = new SessionErrorHub();
        RecordingSink sink = new RecordingSink();
        raise.accept(hub);
        SessionNoticePoster.flush(hub, true, sink);
        raise.accept(hub);
        SessionNoticePoster.flush(hub, true, sink);
        assertEquals(List.of(key), sink.keys);
        assertEquals("[AImbient] ", SessionErrorHub.CHAT_PREFIX);
    }

    private static final class RecordingSink implements NoticeSink {
        private final List<String> keys = new ArrayList<>();

        @Override
        public void post(String langKey) {
            keys.add(langKey);
        }
    }
}
