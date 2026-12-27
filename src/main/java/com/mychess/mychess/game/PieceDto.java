package com.mychess.mychess.game;

import com.mychess.mychess.piece.Color;
import com.mychess.mychess.piece.Piece;
import com.mychess.mychess.piece.PieceType;

/** A piece as exposed by the HTTP API. */
public record PieceDto(Color color, PieceType type) {

    public static PieceDto from(Piece piece) {
        return piece == null ? null : new PieceDto(piece.color(), piece.pieceType());
    }
}
