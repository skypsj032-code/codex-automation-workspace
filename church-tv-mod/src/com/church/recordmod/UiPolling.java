package com.church.recordmod;

/** Shared foreground polling limits for home and mini playback surfaces. */
public final class UiPolling {
    static final int MINI_PLAYER_MS = 1500;
    static final int RECORDING_STATUS_MS = 1500;
    static final int SERMON_CATALOG_MS = 2000;
    static final int MAX_PLAYBACK_ERROR_RETRIES = 16;
    static final int MAX_PREPARE_FAILURE_RETRIES = 8;

    private UiPolling() {}
}