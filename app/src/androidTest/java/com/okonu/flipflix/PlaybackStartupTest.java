package com.okonu.flipflix;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class PlaybackStartupTest {
    @Test public void onlyDefaultPlaybackFallsBackOnce() {
        PlaybackStartup startup = new PlaybackStartup();
        assertEquals(-1, startup.fallback(3));
        startup.begin();
        assertEquals(-1, startup.fallback(0));
        assertEquals(4, startup.fallback(3));
        assertEquals(-1, startup.fallback(4));
        assertEquals(-1, startup.fallback(3));
    }
    @Test public void readyPausedVideoOrManualInteractionPreventsAutomaticSwitch() {
        PlaybackStartup startup = new PlaybackStartup();
        startup.begin();
        PlaybackBackend.State state = new PlaybackBackend.State();
        state.available = true; state.paused = true;
        startup.observe(state);
        assertEquals(-1, startup.fallback(3));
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
}
