package com.mychess.mychess.multiplayer;

public class GameAccessDeniedException extends RuntimeException {

    public GameAccessDeniedException(String message) {
        super(message);
    }
}
