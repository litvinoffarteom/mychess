package com.mychess.mychess.game;

import com.mychess.mychess.board.Move;

/** A played move together with its algebraic notation. */
public record MoveRecord(Move move, String san) {
}
