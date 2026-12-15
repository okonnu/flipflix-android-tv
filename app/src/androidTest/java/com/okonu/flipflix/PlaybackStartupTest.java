package com.okonu.flipflix;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class PlaybackStartupTest {
    @Test public void defaultPlaybackTriesEachWebSourceOnceThenStops() {
        PlaybackStartup startup = new PlaybackStartup();
        assertEquals(-1, startup.fallback(3));
        startup.begin();
        assertEquals(-1, startup.fallback(0));
        assertEquals(4, startup.fallback(3));
        assertEquals(5, startup.fallback(4));
        assertEquals(-1, startup.fallback(5));
        assertEquals(-1, startup.fallback(3));
    }
    @Test public void mereVideoElementDoesNotPreventFallbackButManualInteractionDoes() {
        PlaybackStartup startup = new PlaybackStartup();
        startup.begin();
        PlaybackBackend.State state = new PlaybackBackend.State();
        state.available = true; state.paused = true;
        startup.observe(state);
        assertEquals(4, startup.fallback(3));
        startup.begin(); startup.cancel();
        assertEquals(-1, startup.fallback(3));
    }
    @Test public void missingOrErroredSignalDoesNotSuppressFallbackAndNewTitleResetsIt() {
        PlaybackStartup startup = new PlaybackStartup();
        startup.begin(); startup.observe(null); startup.observe(new PlaybackBackend.State());
        assertEquals(4, startup.fallback(3));
        startup.begin();
        PlaybackBackend.State state = new PlaybackBackend.State(); state.available = true; state.error = 3;
        startup.observe(state);
        assertEquals(4, startup.fallback(3));
    }
    @Test public void realPlaybackAndLaterPausePreventAutomaticSwitch() {
        PlaybackStartup startup = new PlaybackStartup(); startup.begin();
        PlaybackBackend.State state = new PlaybackBackend.State();
        state.available = true; state.duration = 900000; state.paused = false;
        assertFalse(startup.observe(state));
        state.position = 120000; assertFalse("Resume seek is not playback", startup.observe(state));
        state.position = 121000; assertTrue(startup.observe(state));
        state.paused = true; assertTrue(startup.observe(state));
        assertEquals(-1, startup.fallback(3));
        startup.begin(); state.playbackStarted = true;
        assertTrue("A paused video with played frames remains selected", startup.observe(state));
        assertEquals(-1, startup.fallback(3));
    }
    @Test public void eachAttemptHasIndependentProgressAndTimeoutIsBounded() {
        assertEquals(15000, PlaybackStartup.TIMEOUT_MS);
        PlaybackStartup startup = new PlaybackStartup(); startup.begin();
        PlaybackBackend.State state = new PlaybackBackend.State();
        state.available = true; state.duration = 900000; state.position = 1000; state.paused = false;
        assertFalse(startup.observe(state)); assertEquals(4, startup.fallback(3));
        startup.newAttempt(); state.position = 2000;
        assertFalse("Old source time cannot confirm the next source", startup.observe(state));
        assertEquals(-1, startup.fallback(3));
        assertEquals(5, startup.fallback(4));
        assertEquals(-1, startup.fallback(5)); assertTrue(startup.exhausted());
        startup.newAttempt(); assertFalse(startup.exhausted());
    }
    @Test public void bridgeKeepsSelectedProviderSubdomainsButRejectsOtherProvidersAndSpoofing() {
        assertTrue(EmbeddedPlayback.sameProviderHost("vidbolt.xyz", "player.vidbolt.xyz"));
        assertTrue(EmbeddedPlayback.sameProviderHost("bingr.one", "video.bingr.one"));
        assertTrue(EmbeddedPlayback.sameProviderHost("embed.vidrift.in", "embed.vidrift.in"));
        assertFalse(EmbeddedPlayback.sameProviderHost("vidbolt.xyz", "embed.vidrift.in"));
        assertFalse(EmbeddedPlayback.sameProviderHost("vidbolt.xyz", "vidbolt.xyz.evil.test"));
        assertFalse(EmbeddedPlayback.sameProviderHost("vidbolt.xyz", "notvidbolt.xyz"));
    }
}
