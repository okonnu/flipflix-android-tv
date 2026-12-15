package com.okonu.flipflix;

/** Bounded startup chain. A source is tried once; real playback or a manual
 * choice ends automatic switching. History remains owned by recovery. */
final class PlaybackStartup {
    static final long TIMEOUT_MS = 15000;
    private boolean awaitingDefault;
    private int expected = -1;
    private boolean exhausted, confirmed;
    private long previousPosition = -1;
    void begin() { awaitingDefault = true; expected = PlaybackChoice.DEFAULT; exhausted = false; newAttempt(); }
    void cancel() { awaitingDefault = false; }
    boolean automatic() { return awaitingDefault; }
    void restoreAutomatic() { awaitingDefault = expected >= 0; }
    boolean exhausted() { return exhausted; }
    void newAttempt() { confirmed = false; previousPosition = -1; exhausted = false; }
    boolean observe(PlaybackBackend.State state) {
        if (state == null || !state.available || state.error != 0) return confirmed;
        // A loaded element, duration, or seek/resume jump alone is not playback.
        long delta = previousPosition < 0 ? 0 : state.position - previousPosition;
        if (state.playbackStarted || (state.duration > 0 && !state.paused && delta >= 100 && delta <= 10000)) {
            confirmed = true; cancel();
        }
        previousPosition = state.position;
        return confirmed;
    }
    int fallback(int source) {
        if (!awaitingDefault || source != expected) return -1;
        if (source == 5) { exhausted = true; expected = -1; cancel(); return -1; }
        expected = source + 1;
        return expected;
    }
}
