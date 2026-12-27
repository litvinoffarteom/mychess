package com.mychess.mychess.multiplayer;

public record GameSummary(
        String id,
        String name,
        GameVisibility visibility,
        GameStatus status,
        String whitePlayer,
        String blackPlayer,
        int moveCount,
        TimeControl timeControl
) {
}
