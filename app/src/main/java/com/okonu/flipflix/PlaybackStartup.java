package com.okonu.flipflix;

/** One automatic startup attempt, not a provider-switching loop. Manual input or
 * a usable playback signal ends this policy; history remains owned by recovery. */
final class PlaybackStartup {
    private boolean awaitingDefault;
    void begin() { awaitingDefault = true; }
    void cancel() { awaitingDefault = false; }
    void observe(PlaybackBackend.State state) {
        if (state != null && state.available && state.error == 0) cancel();
    }
    int fallback(int source) {
        if (!awaitingDefault || source != PlaybackChoice.DEFAULT) return -1;
        cancel();
        return 4; // Rift Web, once. Fast remains a manual choice.
    }
}
