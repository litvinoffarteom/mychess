package com.mychess.mychess.multiplayer;

public record CreateGameRequest(String name, GameVisibility visibility, String playerName,
                                Integer initialSeconds, Integer incrementSeconds) {

    public CreateGameRequest(String name, GameVisibility visibility, String playerName) {
        this(name, visibility, playerName, null, null);
    }
}
