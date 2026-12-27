package com.mychess.mychess.multiplayer;

import com.mychess.mychess.piece.Color;

/** Snapshot of the chess clock at {@code serverTime} (epoch milliseconds). */
public record ClockDto(
        long whiteMs,
        long blackMs,
        Color activeColor,
        boolean running,
        long serverTime
) {
}
