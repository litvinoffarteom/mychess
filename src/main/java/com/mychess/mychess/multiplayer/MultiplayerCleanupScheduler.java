package com.mychess.mychess.multiplayer;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class MultiplayerCleanupScheduler {

    private final MultiplayerService multiplayerService;

    public MultiplayerCleanupScheduler(MultiplayerService multiplayerService) {
        this.multiplayerService = multiplayerService;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void cleanup() {
        multiplayerService.cleanupStaleGames();
    }

    @Scheduled(fixedDelay = 1_000, initialDelay = 1_000)
    public void tickClocks() {
        multiplayerService.tickClocks();
    }
}
