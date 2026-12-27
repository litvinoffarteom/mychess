package com.mychess.mychess.multiplayer;

import com.mychess.mychess.game.GameState;
import com.mychess.mychess.piece.Color;

public record MultiplayerGameView(
        String id,
        String name,
        GameVisibility visibility,
        String joinCode,
        GameStatus status,
        String whitePlayer,
        String blackPlayer,
        boolean whiteConnected,
        boolean blackConnected,
        Color yourColor,
        String result,
        String resultReason,
        boolean drawOfferedByYou,
        boolean drawOfferedByOpponent,
        boolean takebackRequestedByYou,
        boolean takebackRequestedByOpponent,
        boolean rematchRequestedByYou,
        boolean rematchRequestedByOpponent,
        long version,
        TimeControl timeControl,
        ClockDto clock,
        GameState game
) {
}
