package com.mychess.mychess.multiplayer;

/** Application events published by {@link MultiplayerService} for real-time updates. */
public final class MultiplayerEvents {

    private MultiplayerEvents() {
    }

    public record GameUpdated(String gameId) {
    }

    public record GameDeleted(String gameId) {
    }

    public record LobbyUpdated() {
    }
}
