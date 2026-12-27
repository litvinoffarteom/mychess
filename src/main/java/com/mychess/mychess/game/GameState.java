package com.mychess.mychess.game;

import com.mychess.mychess.board.Move;
import com.mychess.mychess.piece.Color;

import java.util.List;

/** Snapshot of the game state returned to the client. */
public record GameState(
        List<List<PieceDto>> board,
        Color sideToMove,
        boolean inCheck,
        boolean checkmate,
        boolean stalemate,
        boolean gameOver,
        String result,
        List<Move> legalMoves,
        Move lastMove,
        List<MoveRecord> history,
        List<PieceDto> capturedByWhite,
        List<PieceDto> capturedByBlack
) {
}
